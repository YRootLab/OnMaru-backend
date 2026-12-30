import test from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import pg from 'pg';
import {collect,deliver} from './index.mjs';

test('retry, expiry, duplicate collection and concurrent claim on disposable PostgreSQL', {
  skip: !process.env.PUSH_TEST_DB
}, async () => {
  const db=new pg.Pool({connectionString:process.env.PUSH_TEST_DB,options:'-c search_path=onmaru,public'});
  const owner=randomUUID(), other=randomUUID(), place=randomUUID(), device=randomUUID();
  const id='p-'+place;
  try {
    await db.query("INSERT INTO identity_members VALUES ($1,'ACTIVE',now()),($2,'ACTIVE',now())",[owner,other]);
    await db.query("INSERT INTO catalog_place_identity VALUES ($1,now())",[place]);
    await db.query('INSERT INTO catalog_place_public_ids(public_id,place_id) VALUES ($1,$2)',[id,place]);
    await db.query('INSERT INTO journey_saved_places VALUES (gen_random_uuid(),$1,$2,now())',[owner,id]);
    await db.query("INSERT INTO push_devices(id,member_id,endpoint,p256dh,auth_secret) VALUES ($1,$2,$3,'x','y')",[device,owner,'https://fcm.googleapis.com/send/'+device]);
    await db.query("INSERT INTO community_visit_reviews(id,member_id,place_id,text,status,created_at) VALUES (gen_random_uuid(),$1,$2,'test','PUBLISHED',now())",[other,place]);
    await Promise.all([db.query(collect),db.query(collect)]);
    await db.query("DELETE FROM push_outbox WHERE device_id=$1 AND topic='weekly'",[device]);
    const jobs=async()=> (await db.query('SELECT * FROM push_outbox WHERE device_id=$1',[device])).rows;
    assert.equal((await jobs()).length,1);
    let calls=0;
    const send=async()=>{calls++;return {statusCode:503}};
    await Promise.all([deliver(db,send),deliver(db,send)]);
    assert.equal(calls,1);
    assert.equal((await jobs())[0].attempts,1);
    await db.query('UPDATE push_outbox SET available_at=now() WHERE device_id=$1',[device]);
    await deliver(db,async()=>({statusCode:201}));
    assert.equal((await jobs())[0].result,'sent');
    await db.query("INSERT INTO push_outbox(device_id,topic,event_key,expires_at) VALUES ($1,'edit','test',now()+interval '1 hour')",[device]);
    await deliver(db,async()=>{throw {statusCode:410}});
    assert.equal((await jobs()).length,0);
  } finally {
    await db.query('DELETE FROM push_devices WHERE member_id=$1',[owner]);
    await db.query('DELETE FROM community_visit_reviews WHERE place_id=$1',[place]);
    await db.query('DELETE FROM journey_saved_places WHERE member_id=$1',[owner]);
    await db.query('DELETE FROM catalog_place_public_ids WHERE public_id=$1',[id]);
    await db.query('DELETE FROM catalog_place_identity WHERE id=$1',[place]);
    await db.query('DELETE FROM identity_members WHERE id IN ($1,$2)',[owner,other]);
    await db.end();
  }
});
