CREATE SEQUENCE country_code_seq START 101;

CREATE INDEX ix_tickets_open   ON support_tickets(id) WHERE status = 'OPEN';
CREATE INDEX ix_enquiries_open ON enquiries(id) WHERE status = 'OPEN';
