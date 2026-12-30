WITH targets AS (
 SELECT d.id, 'weekly' topic, date_trunc('week',now() AT TIME ZONE 'Asia/Seoul')::date::text event_key,
        now()+interval '12 hours' expiry
 FROM push_devices d
 WHERE extract(isodow FROM now() AT TIME ZONE 'Asia/Seoul')=1
   AND extract(hour FROM now() AT TIME ZONE 'Asia/Seoul')=10
 UNION ALL
 SELECT d.id,'review',r.id::text,r.created_at+interval '24 hours'
 FROM push_devices d JOIN journey_saved_places s ON s.member_id=d.member_id
 JOIN catalog_place_public_ids p ON p.public_id=s.place_id
 JOIN community_visit_reviews r ON r.place_id=p.place_id
 WHERE r.status='PUBLISHED' AND r.member_id<>d.member_id
   AND r.created_at>greatest(d.subscribed_at,s.saved_at,now()-interval '24 hours')
 UNION ALL
 SELECT d.id,'festival',f.public_id,i.created_at+interval '1 day'
 FROM push_devices d JOIN journey_saved_places s ON s.member_id=d.member_id
 JOIN catalog_active_datasets a ON a.dataset='kto-korean-tour'
 JOIN map_place_read_projection h ON h.revision_id=a.revision_id AND h.public_id=s.place_id
 JOIN map_place_read_projection f ON f.revision_id=a.revision_id AND f.display_category='FESTIVAL'
 JOIN catalog_place_identity i ON i.id=f.place_id
 WHERE h.status='ACTIVE' AND f.status='ACTIVE' AND h.place_id<>f.place_id
   AND i.created_at>greatest(d.subscribed_at,s.saved_at,now()-interval '1 day')
   AND ST_DWithin(h.location_geom::geography,f.location_geom::geography,3000)
 UNION ALL
 SELECT d.id,'edit',e.plan_id::text||':'||floor(extract(epoch FROM e.created_at)/600),e.created_at+interval '30 minutes'
 FROM push_devices d JOIN map_room_members m ON m.member_id=d.member_id
 JOIN map_rooms r ON r.id=m.room_id AND r.status='ACTIVE'
 JOIN trip_plans p ON p.room_id=r.id JOIN trip_events e ON e.plan_id=p.id
 WHERE e.actor_id<>d.member_id AND e.kind IN ('edit','memo')
   AND e.created_at>greatest(m.joined_at,d.subscribed_at,now()-interval '30 minutes')
 UNION ALL
 SELECT d.id,'departure',s.id::text||':'||t.service_date,t.service_date::timestamp AT TIME ZONE 'Asia/Seoul'+s.fixed_start_min*interval '1 minute'
 FROM push_devices d JOIN map_room_members m ON m.member_id=d.member_id
 JOIN map_rooms r ON r.id=m.room_id AND r.status='ACTIVE'
 JOIN trip_plans p ON p.room_id=r.id JOIN trip_days t ON t.plan_id=p.id
 JOIN trip_stops s ON s.day_id=t.id AND s.position=1
 WHERE t.service_date BETWEEN (now() AT TIME ZONE 'Asia/Seoul')::date AND (now() AT TIME ZONE 'Asia/Seoul')::date+1
   AND s.fixed_start_min IS NOT NULL
)
INSERT INTO push_outbox(device_id,topic,event_key,expires_at)
SELECT id,topic,event_key,expiry FROM targets
WHERE expiry>now() AND (topic<>'departure' OR expiry<=now()+interval '10 minutes')
ON CONFLICT DO NOTHING
