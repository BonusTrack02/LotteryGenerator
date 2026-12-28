const { randomUUID } = require('node:crypto');
const { FieldValue, Timestamp } = require('@google-cloud/firestore');
const { GoogleAuth } = require('google-auth-library');
const { readLatestStoredDraw } = require('./draw-store');

const drawTopic = 'lotto_draw_results_v1';
const leaseMillis = 5 * 60 * 1000;

function drawMessage(round) {
  if (!Number.isSafeInteger(round) || round < 1 || round > 2147483647) {
    throw new Error(`Invalid notification round: ${round}`);
  }
  return {
    topic: drawTopic,
    data: { type: 'draw_result', round: String(round) },
    android: { priority: 'high', ttl: '86400s', collapse_key: 'draw_result' },
  };
}

function createDrawNotificationSender(projectId, auth = new GoogleAuth({
  scopes: ['https://www.googleapis.com/auth/firebase.messaging'],
})) {
  if (typeof projectId !== 'string' || !/^[a-z][a-z0-9-]{4,28}[a-z0-9]$/.test(projectId)) {
    throw new Error('Specify a valid Firebase project ID before sending notifications');
  }
  return async (round) => {
    const message = drawMessage(round);
    const client = await auth.getClient();
    const { data } = await client.request({
      url: `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`,
      method: 'POST',
      data: { message },
      timeout: 30000,
      // Retry via the durable outbox, including when a send response is lost.
      retry: false,
    });
    if (typeof data?.name !== 'string' || !data.name) {
      throw new Error('FCM did not return a message ID');
    }
    return data.name;
  };
}

async function flushDrawNotifications(db, send, now = Date.now) {
  const pending = await db.collection('drawNotifications').where('completedAt', '==', null).limit(100).get();
  const result = { sent: 0, skipped: 0, pending: 0 };
  if (pending.empty) return result;
  const latest = await readLatestStoredDraw(db);
  if (!latest) throw new Error('Cannot notify without a stored draw result');

  for (const document of pending.docs) {
    const owner = randomUUID();
    const claim = await db.runTransaction(async (transaction) => {
      const snapshot = await transaction.get(document.ref);
      if (!snapshot.exists) return 'done';
      const notification = snapshot.data();
      if (notification.completedAt != null) return 'done';
      drawMessage(notification.round);
      if (document.id !== String(notification.round) || notification.round > latest.round) {
        throw new Error(`Notification ${document.id} does not match a published draw`);
      }
      if (notification.leaseUntil && notification.leaseUntil.toMillis() > now()) return 'busy';
      if (notification.round < latest.round) {
        transaction.update(document.ref, {
          status: 'superseded', completedAt: FieldValue.serverTimestamp(),
          leaseOwner: null, leaseUntil: null,
        });
        return 'skipped';
      }
      transaction.update(document.ref, {
        status: 'sending', leaseOwner: owner, leaseUntil: Timestamp.fromMillis(now() + leaseMillis),
        attempts: (notification.attempts || 0) + 1, lastAttemptAt: FieldValue.serverTimestamp(),
      });
      return notification.round;
    });

    if (claim === 'busy') { result.pending++; continue; }
    if (claim === 'skipped') { result.skipped++; continue; }
    if (claim === 'done') continue;

    try {
      const messageId = await send(claim);
      await db.runTransaction(async (transaction) => {
        const snapshot = await transaction.get(document.ref);
        if (snapshot.data()?.leaseOwner !== owner) {
          throw new Error(`Notification lease lost for round ${claim}`);
        }
        transaction.update(document.ref, {
          status: 'sent', messageId, completedAt: FieldValue.serverTimestamp(),
          leaseOwner: null, leaseUntil: null,
        });
      });
      result.sent++;
    } catch (error) {
      await db.runTransaction(async (transaction) => {
        const snapshot = await transaction.get(document.ref);
        if (snapshot.data()?.leaseOwner === owner) {
          transaction.update(document.ref, { status: 'pending', leaseOwner: null, leaseUntil: null });
        }
      });
      throw new Error(`Notification failed for draw ${claim}: ${error.message}`, { cause: error });
    }
  }
  return result;
}

module.exports = { createDrawNotificationSender, drawMessage, flushDrawNotifications };
