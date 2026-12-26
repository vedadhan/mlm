-- Members with some documents approved and nothing pending or rejected were shown as "not uploaded",
-- so they disappeared from the KYC list after the approval.
UPDATE members m SET kyc_status = 'PARTIAL'
WHERE m.kyc_status = 'NOT_UPLOADED'
  AND EXISTS (SELECT 1 FROM kyc_documents k WHERE k.member_id = m.id AND k.is_current AND k.status = 'APPROVED');
