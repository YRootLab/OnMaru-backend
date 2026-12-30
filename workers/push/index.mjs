import pg from 'pg';
import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';
import { setVapidDetails, sendNotification } from 'web-push';

export const collect = readFileSync(new URL('./collect.sql', import.meta.url), 'utf8');
const claim = `
WITH picked AS (
 SELECT id FROM push_outbox WHERE result IS NULL AND available_at<=now()
 AND expires_at>now() AND attempts<5 ORDER BY available_at LIMIT 1 FOR UPDATE SKIP LOCKED
)
UPDATE push_outbox o SET attempts=attempts+1, available_at=now()+interval '2 minutes'
FROM picked p,push_devices d WHERE o.id=p.id AND d.id=o.device_id
RETURNING o.*,d.endpoint,d.auth_secret,d.p256dh,extract(epoch FROM o.expires_at-now()) AS ttl`;

export async function deliver(db, send = sendNotification) {
  const { rows: [job] } = await db.query(claim);
  if (!job) return false;
  let status = 0;
  try {
    const url = new URL(job.endpoint);
    if (!['https://fcm.googleapis.com','https://updates.push.services.mozilla.com','https://web.push.apple.com'].includes(url.origin)
        || url.username || url.password) throw Object.assign(new Error(), {statusCode:400});
    const res = await send({endpoint:job.endpoint, keys:{p256dh:job.p256dh,auth:job.auth_secret}},
      JSON.stringify({topic:job.topic,id:job.id}), {TTL:Math.min(3600,Math.floor(job.ttl)),timeout:10000});
    status = res.statusCode;
  } catch (error) { status = error.statusCode || 0; }
  if ([404,410].includes(status)) {
    await db.query('DELETE FROM push_devices WHERE id=$1',[job.device_id]);
  } else {
    const success = status>=200 && status<300;
    const retry = !status || status>=500 || [408,429].includes(status);
    const result = success ? 'sent' : retry && job.attempts<5 ? null : 'failed';
    await db.query(`UPDATE push_outbox SET result=$1,available_at=now()+$2*interval '1 second'
      WHERE id=$3 AND attempts=$4`,[result,30*2**job.attempts,job.id,job.attempts]);
  }
  console.info(JSON.stringify({topic:job.topic,status,attempt:job.attempts}));
  return true;
}

if (process.argv[1] && import.meta.url===pathToFileURL(process.argv[1]).href) {
  const env=process.env;
  if (env.ONMARU_PUSH_ENABLED!=='true' || !env.DATABASE_URL) throw new Error('Push disabled or missing DB');
  setVapidDetails(env.VAPID_SUBJECT,env.ONMARU_PUSH_PUBLIC_KEY,env.VAPID_PRIVATE_KEY);
  const db=new pg.Pool({connectionString:env.DATABASE_URL,options:'-c search_path=onmaru,public',statement_timeout:30000});
  try {
    await db.query(collect);
    await db.query("DELETE FROM push_outbox WHERE expires_at<now()-interval '8 days'");
    for(let n=0;n<100 && await deliver(db);n++) { /* bounded one-shot worker */ }
  } finally { await db.end(); }
}
