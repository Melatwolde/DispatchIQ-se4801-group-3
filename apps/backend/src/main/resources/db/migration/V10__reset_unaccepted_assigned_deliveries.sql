UPDATE deliveries d
SET status = 'PENDING'
WHERE d.status = 'ASSIGNED'
  AND NOT EXISTS (
      SELECT 1
      FROM assignments a
      WHERE a.delivery_id = d.id
        AND a.status IN ('ACCEPTED', 'IN_TRANSIT', 'COMPLETED')
  );
