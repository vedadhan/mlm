-- One open request per email and per mobile number, even when two are submitted at the same moment.
CREATE UNIQUE INDEX ux_join_requests_email  ON join_requests(email)  WHERE status = 'PENDING';
CREATE UNIQUE INDEX ux_join_requests_mobile ON join_requests(mobile) WHERE status = 'PENDING';
