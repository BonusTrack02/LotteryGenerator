const assert = require('node:assert/strict');
const { test } = require('node:test');
const { Timestamp } = require('@google-cloud/firestore');
const { saveDraws } = require('../draw-store');
const { syncAndNotifyDraws, syncDraws } = require('../sync-draws');
const { createDrawNotificationSender, drawMessage, flushDrawNotifications } = require('../draw-notifications');

const first = { round: 1, drawDate: '2002-12-07', numbers: [10, 23, 29, 33, 37, 40], bonusNumber: 16 };
const second = { round: 2, drawDate: '2002-12-14', numbers: [9, 13, 21, 25, 32, 42], bonusNumber: 2 };
const third = { round: 3, drawDate: '2002-12-21', numbers: [11, 16, 19, 21, 27, 31], bonusNumber: 30 };

// Transactional in-memory test double: writes commit together and reads must
// precede writes, matching the Firestore operations used by the sync pipeline.
class Database {
  constructor(draws = [first]) {
    this.documents = new Map(draws.map((draw) => [`draws/${draw.round}`, draw]));
    this.tail = Promise.resolve();
    this.failNextCommit = false;
  }

  collection(path) {
    const query = (filters = [], ordering = null, limit = Infinity) => ({
      doc: (id) => ({ path: `${path}/${id}`, id }),
      where: (field, operation, value) => {
        assert.equal(operation, '==');
        return query([...filters, [field, value]], ordering, limit);
      },
      orderBy: (field, direction) => query(filters, [field, direction], limit),
      limit: (count) => query(filters, ordering, count),
      get: async () => {
        let entries = [...this.documents].filter(([key, data]) =>
          key.startsWith(`${path}/`) && filters.every(([field, value]) => data[field] === value));
        if (ordering) {
          const [field, direction] = ordering;
          entries.sort((left, right) => (left[1][field] - right[1][field]) * (direction === 'desc' ? -1 : 1));
        }
        const docs = entries.slice(0, limit).map(([key]) => this.snapshot({ path: key, id: key.split('/').at(-1) }));
        return { empty: docs.length === 0, docs };
      },
    });
    return query();
  }

  snapshot(reference, documents = this.documents) {
    const data = documents.get(reference.path);
    return { id: reference.id, ref: reference, exists: data !== undefined, data: () => data && { ...data } };
  }

  runTransaction(block) {
    const execution = this.tail.then(async () => {
      const draft = new Map(this.documents);
      let hasWritten = false;
      const read = (reference) => {
        assert.equal(hasWritten, false, 'Firestore reads must precede writes');
        return this.snapshot(reference, draft);
      };
      const result = await block({
        get: async (reference) => read(reference),
        getAll: async (...references) => references.map(read),
        create: (reference, data) => {
          hasWritten = true;
          if (draft.has(reference.path)) throw new Error('Document already exists');
          draft.set(reference.path, { ...data });
        },
        update: (reference, data) => {
          hasWritten = true;
          assert(draft.has(reference.path));
          draft.set(reference.path, { ...draft.get(reference.path), ...data });
        },
      });
      if (this.failNextCommit) {
        this.failNextCommit = false;
        throw new Error('Commit unavailable');
      }
      this.documents = draft;
      return result;
    });
    this.tail = execution.catch(() => {});
    return execution;
  }

  enqueue(round, fields = {}) {
    this.documents.set(`drawNotifications/${round}`, { round, status: 'pending', completedAt: null, ...fields });
  }
}

function officialResponse(draw) {
  return async () => Response.json({ data: { list: [{
    ltEpsd: draw.round, ltRflYmd: draw.drawDate.replaceAll('-', ''), bnsWnNo: draw.bonusNumber,
    ...Object.fromEntries(draw.numbers.map((number, index) => [`tm${index + 1}WnNo`, number])),
  }] } });
}

test('FCM message matches the Android data-only contract', () => {
  assert.deepEqual(drawMessage(1250), {
    topic: 'lotto_draw_results_v1',
    data: { type: 'draw_result', round: '1250' },
    android: { priority: 'high', ttl: '86400s', collapse_key: 'draw_result' },
  });
  for (const round of [0, -1, 1.5, NaN, 2147483648]) {
    assert.throws(() => drawMessage(round), /Invalid notification round/);
  }
});

test('sender uses authenticated FCM HTTP v1 with bounded requests and no implicit send retry', async () => {
  let request;
  const auth = { getClient: async () => ({ request: async (options) => {
    request = options;
    return { data: { name: 'projects/lottery-test/messages/123' } };
  } }) };
  const send = createDrawNotificationSender('lottery-test', auth);
  assert.equal(await send(1250), 'projects/lottery-test/messages/123');
  assert.equal(request.url, 'https://fcm.googleapis.com/v1/projects/lottery-test/messages:send');
  assert.equal(request.method, 'POST');
  assert.deepEqual(request.data, { message: drawMessage(1250) });
  assert.equal(request.timeout, 30000);
  assert.equal(request.retry, false);
  assert.throws(() => createDrawNotificationSender('bad/project', auth), /valid Firebase project ID/);
  const noId = { getClient: async () => ({ request: async () => ({ data: {} }) }) };
  await assert.rejects(createDrawNotificationSender('lottery-test', noId)(1250), /message ID/);
});

test('seed and sync without opt-in never queue notifications', async () => {
  const db = new Database([]);
  await saveDraws(db, [first]);
  await syncDraws(db, second.drawDate, officialResponse(second));
  assert(db.documents.has('draws/2'));
  assert.equal([...db.documents.keys()].filter((path) => path.startsWith('drawNotifications/')).length, 0);
});

test('catch-up imports queue only the latest result and retries do not requeue it', async () => {
  const db = new Database();
  await saveDraws(db, [second, third], { queueNotification: true });
  assert(!db.documents.has('drawNotifications/2'));
  assert.equal(db.documents.get('drawNotifications/3').status, 'pending');
  assert.deepEqual(await saveDraws(db, [third], { queueNotification: true }), { inserted: 0, unchanged: 1 });
});

test('result and notification are atomic if an outbox write fails', async () => {
  const db = new Database();
  db.enqueue(2);
  await assert.rejects(saveDraws(db, [second], { queueNotification: true }), /already exists/);
  assert(!db.documents.has('draws/2'));
});

test('failed FCM send is retried on the next scheduled run even with the result already stored', async () => {
  const db = new Database();
  await assert.rejects(syncAndNotifyDraws(db, async () => {
    assert(db.documents.has('draws/2'), 'Result must be committed before sending');
    throw new Error('FCM unavailable');
  }, second.drawDate, officialResponse(second)), /FCM unavailable/);
  assert.equal(db.documents.get('drawNotifications/2').status, 'pending');
  assert.equal(db.documents.get('drawNotifications/2').attempts, 1);

  let sent = 0;
  const send = async (round) => { assert.equal(round, 2); sent++; return 'message-2'; };
  const noSource = () => assert.fail('Stored scheduled results do not require a source request');
  const result = await syncAndNotifyDraws(db, send, second.drawDate, noSource);
  assert.equal(result.inserted, 0);
  assert.equal(result.notifications.sent, 1);
  assert.equal(db.documents.get('drawNotifications/2').status, 'sent');
  await syncAndNotifyDraws(db, send, second.drawDate, noSource);
  assert.equal(sent, 1);
});

test('superseded pending draws do not produce a backlog of old alerts', async () => {
  const db = new Database([first, second, third]);
  db.enqueue(2);
  db.enqueue(3);
  const rounds = [];
  const result = await flushDrawNotifications(db, async (round) => { rounds.push(round); return 'message-3'; });
  assert.deepEqual(rounds, [3]);
  assert.deepEqual(result, { sent: 1, skipped: 1, pending: 0 });
  assert.equal(db.documents.get('drawNotifications/2').status, 'superseded');
});

test('concurrent workers respect the send lease', async () => {
  const db = new Database([second]);
  db.enqueue(2);
  let release;
  let started;
  const sending = new Promise((resolve) => { started = resolve; });
  const wait = new Promise((resolve) => { release = resolve; });
  const worker = flushDrawNotifications(db, async () => { started(); await wait; return 'message-2'; });
  await sending;
  try {
    const other = await flushDrawNotifications(db, () => assert.fail('Already leased'));
    assert.deepEqual(other, { sent: 0, skipped: 0, pending: 1 });
  } finally {
    release();
  }
  assert.equal((await worker).sent, 1);
});

test('a crashed worker can be retried after its lease expires', async () => {
  const db = new Database([second]);
  db.enqueue(2, { status: 'sending', leaseOwner: 'old-worker', leaseUntil: Timestamp.fromMillis(1000) });
  assert.equal((await flushDrawNotifications(db, () => assert.fail('Lease is still active'), () => 999)).pending, 1);
  assert.equal((await flushDrawNotifications(db, async () => 'message-2', () => 1001)).sent, 1);
});

test('a lost send confirmation stays retryable for client-side duplicate suppression', async () => {
  const db = new Database([second]);
  db.enqueue(2);
  await assert.rejects(flushDrawNotifications(db, async () => {
    db.failNextCommit = true;
    return 'message-2';
  }), /Commit unavailable/);
  assert.equal(db.documents.get('drawNotifications/2').status, 'pending');
  assert.equal((await flushDrawNotifications(db, async () => 'message-2-retry')).sent, 1);
});

test('invalid or unpublished notification rounds fail without sending', async () => {
  const db = new Database([first]);
  db.enqueue(2);
  await assert.rejects(flushDrawNotifications(db, () => assert.fail('Not a published result')), /published draw/);
});
