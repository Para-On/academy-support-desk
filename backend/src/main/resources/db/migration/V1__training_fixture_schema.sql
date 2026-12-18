CREATE TABLE practice_notes(id BIGINT PRIMARY KEY, title VARCHAR(160) NOT NULL);
CREATE TABLE events(id BIGINT AUTO_INCREMENT PRIMARY KEY, actor_id INT NOT NULL, entity_type VARCHAR(30) NOT NULL,
    entity_id BIGINT NOT NULL, action VARCHAR(32) NOT NULL, quantity_delta INT DEFAULT 0, occurred_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6));
CREATE TABLE departments(id BIGINT PRIMARY KEY,name VARCHAR(80) UNIQUE NOT NULL);
CREATE TABLE agents(id BIGINT PRIMARY KEY,name VARCHAR(80) NOT NULL);
CREATE TABLE services(id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(12) UNIQUE NOT NULL,name VARCHAR(100) NOT NULL,
    department_id BIGINT NOT NULL,response_minutes INT NOT NULL,active BOOLEAN NOT NULL DEFAULT TRUE,
    CHECK(response_minutes BETWEEN 15 AND 480 AND MOD(response_minutes,15)=0), FOREIGN KEY(department_id) REFERENCES departments(id));
CREATE TABLE routes(id BIGINT AUTO_INCREMENT PRIMARY KEY,service_id BIGINT NOT NULL,agent_id BIGINT NOT NULL,
    enabled BOOLEAN NOT NULL,UNIQUE(service_id,agent_id), FOREIGN KEY(service_id) REFERENCES services(id), FOREIGN KEY(agent_id) REFERENCES agents(id));
CREATE TABLE cases(id BIGINT AUTO_INCREMENT PRIMARY KEY,service_id BIGINT NOT NULL,requester_id INT NOT NULL,subject VARCHAR(100) NOT NULL,
    details VARCHAR(500) NOT NULL,submitted_at DATETIME NOT NULL,due_at DATETIME NOT NULL,status VARCHAR(16) DEFAULT 'OPEN',
    owner_id BIGINT,claimed_at TIMESTAMP(6) NULL,resolved_at TIMESTAMP(6) NULL,resolution VARCHAR(300),
    active_marker INT AS (IF(status='RESOLVED',NULL,1)), UNIQUE(requester_id,service_id,subject,active_marker),
    FOREIGN KEY(service_id) REFERENCES services(id),FOREIGN KEY(owner_id) REFERENCES agents(id));
