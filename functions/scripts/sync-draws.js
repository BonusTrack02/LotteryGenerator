const { parseArgs } = require('node:util');
const { Firestore } = require('@google-cloud/firestore');
const { latestSaturday, syncDraws, syncAndNotifyDraws } = require('../sync-draws');
const { createDrawNotificationSender } = require('../draw-notifications');

async function main() {
  const { values } = parseArgs({
    options: {
      project: { type: 'string' },
      scheduled: { type: 'boolean' },
      notify: { type: 'boolean' },
    },
  });
  if (!values.project) {
    throw new Error('Specify --project <project-id> before syncing Firestore');
  }

  const db = new Firestore({ projectId: values.project });
  try {
    const expectedDate = values.scheduled ? latestSaturday() : null;
    const result = values.notify
      ? await syncAndNotifyDraws(db, createDrawNotificationSender(values.project), expectedDate)
      : await syncDraws(db, expectedDate);
    console.log(`Firestore (${values.project}): latest round ${result.latestRound}, inserted ${result.inserted}, already present ${result.unchanged}`);
    if (result.notifications) {
      const { sent, skipped, pending } = result.notifications;
      console.log(`Draw notifications: sent ${sent}, superseded ${skipped}, leased ${pending}`);
    }
  } finally {
    await db.terminate();
  }
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
