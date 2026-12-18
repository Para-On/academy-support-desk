-- T05 • Prepared relationship and workflow fixtures for the scratch database.
-- Run this AFTER your own departments and services DDL, and after inserting services 11 and 12:
--   docker compose exec -T db sh -c 'MYSQL_PWD=$MYSQL_PASSWORD mysql -u learner scratch' < database/practice/T05-relationship-fixtures.sql
-- It assumes your service table is named services with a BIGINT primary key id.
DROP TABLE IF EXISTS practice_cases;
DROP TABLE IF EXISTS practice_routes;
DROP TABLE IF EXISTS practice_agents;
CREATE TABLE practice_agents(id BIGINT PRIMARY KEY, name VARCHAR(80) NOT NULL);
CREATE TABLE practice_routes(id BIGINT AUTO_INCREMENT PRIMARY KEY, service_id BIGINT NOT NULL, agent_id BIGINT NOT NULL,
    enabled BOOLEAN NOT NULL,
    FOREIGN KEY(service_id) REFERENCES services(id), FOREIGN KEY(agent_id) REFERENCES practice_agents(id));
CREATE TABLE practice_cases(id BIGINT AUTO_INCREMENT PRIMARY KEY, service_id BIGINT NOT NULL, requester_id INT NOT NULL,
    subject VARCHAR(100) NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'OPEN', owner_id BIGINT NULL,
    due_at DATETIME NOT NULL,
    FOREIGN KEY(service_id) REFERENCES services(id), FOREIGN KEY(owner_id) REFERENCES practice_agents(id));
INSERT INTO practice_agents VALUES (21,'Alex'),(22,'Sam');
INSERT INTO practice_routes(service_id,agent_id,enabled) VALUES (11,21,TRUE),(12,21,TRUE),(11,22,TRUE);
INSERT INTO practice_cases(service_id,requester_id,subject,status,owner_id,due_at) VALUES
    (11,11,'Network down','OPEN',NULL,'2026-06-15 03:00:00'),(12,12,'VPN refuses login','ASSIGNED',21,'2026-06-15 04:00:00');
-- Invalid reference check: run this on its own and record the error you get.
-- INSERT INTO practice_cases(service_id,requester_id,subject,due_at) VALUES (999,11,'No such service','2026-06-15 03:00:00');
