-- ═══════════════════════════════════════════════════════════════════════════
-- GePP Database Schema - MySQL 8.0
-- Government e-Procurement Portal
-- 
-- Schema Version: 3.2.1
-- Last Modified: 14-Feb-2026
-- Author: Rajesh.K (NIC/DBA)
-- Ref: NIC/GePP/DB/SCHEMA-v3.2.1
--
-- IMPORTANT: Execute in order. Foreign key constraints depend on table
-- creation sequence. Run on gepp-db-01.nic.internal:3306
-- ═══════════════════════════════════════════════════════════════════════════

CREATE DATABASE IF NOT EXISTS gepp_procurement
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE gepp_procurement;

-- ── Users Table ─────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    full_name VARCHAR(200),
    mobile_number VARCHAR(15),
    role ENUM('VENDOR','PROCUREMENT_OFFICER','EVALUATOR','FINANCE_OFFICER',
              'DEPARTMENT_HEAD','ADMIN','SUPER_ADMIN','AUDITOR') NOT NULL DEFAULT 'VENDOR',
    company_name VARCHAR(300),
    gst_number VARCHAR(20),
    pan_number VARCHAR(12),
    designation VARCHAR(200),
    department VARCHAR(200),
    employee_code VARCHAR(30),
    is_active BOOLEAN DEFAULT TRUE,
    is_email_verified BOOLEAN DEFAULT FALSE,
    is_locked BOOLEAN DEFAULT FALSE,
    failed_login_attempts INT DEFAULT 0,
    lockout_time DATETIME,
    last_login DATETIME,
    last_password_change DATETIME,
    password_reset_token VARCHAR(255),
    password_reset_expiry DATETIME,
    dsc_serial_number VARCHAR(100),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    INDEX idx_user_role (role),
    INDEX idx_user_active (is_active),
    INDEX idx_user_dept (department),
    INDEX idx_user_emp_code (employee_code)
) ENGINE=InnoDB;

-- ── Tenders Table ───────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tenders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tender_number VARCHAR(50) NOT NULL UNIQUE,
    title VARCHAR(500) NOT NULL,
    department VARCHAR(200) NOT NULL,
    description TEXT,
    category VARCHAR(100),
    estimated_value DECIMAL(15,2) NOT NULL,
    earnest_money_deposit DECIMAL(15,2),
    tender_fee DECIMAL(10,2),
    published_date DATE NOT NULL,
    submission_deadline DATETIME NOT NULL,
    technical_opening_date DATETIME,
    financial_opening_date DATETIME,
    status ENUM('DRAFT','PUBLISHED','OPEN','UNDER_EVALUATION','AWARDED',
                'CANCELLED','CLOSED','RETENDERED') NOT NULL DEFAULT 'DRAFT',
    tender_type ENUM('OPEN','LIMITED','SINGLE_SOURCE','TWO_STAGE',
                     'REVERSE_AUCTION','FRAMEWORK_AGREEMENT'),
    bid_validity_days INT DEFAULT 90,
    pre_bid_meeting_date DATETIME,
    corrigendum_number INT DEFAULT 0,
    document_download_url VARCHAR(500),
    is_two_envelope BOOLEAN DEFAULT TRUE,
    requires_emd BOOLEAN DEFAULT TRUE,
    created_by BIGINT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    INDEX idx_tender_status (status),
    INDEX idx_tender_dept (department),
    INDEX idx_tender_deadline (submission_deadline),
    INDEX idx_tender_category (category),
    FOREIGN KEY (created_by) REFERENCES users(id)
) ENGINE=InnoDB;

-- ── Bids Table ──────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS bids (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tender_id BIGINT NOT NULL,
    vendor_id BIGINT NOT NULL,
    bid_amount DECIMAL(15,2) NOT NULL,
    technical_score DECIMAL(5,2),
    financial_score DECIMAL(5,2),
    combined_score DECIMAL(5,2),
    status ENUM('DRAFT','SUBMITTED','OPENED','TECHNICALLY_QUALIFIED',
                'TECHNICALLY_REJECTED','FINANCIALLY_EVALUATED',
                'AWARDED','REJECTED','WITHDRAWN') NOT NULL DEFAULT 'DRAFT',
    technical_doc_path VARCHAR(500),
    financial_doc_path VARCHAR(500),
    emd_reference VARCHAR(100),
    dsc_verified BOOLEAN DEFAULT FALSE,
    dsc_timestamp DATETIME,
    hash_value VARCHAR(128),
    remarks TEXT,
    submitted_at DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_bid_tender (tender_id),
    INDEX idx_bid_vendor (vendor_id),
    INDEX idx_bid_status (status),
    FOREIGN KEY (tender_id) REFERENCES tenders(id),
    FOREIGN KEY (vendor_id) REFERENCES users(id)
) ENGINE=InnoDB;

-- ── Audit Log ───────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS audit_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT,
    username VARCHAR(50),
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(50),
    entity_id BIGINT,
    details TEXT,
    ip_address VARCHAR(45),
    user_agent VARCHAR(500),
    session_id VARCHAR(100),
    timestamp DATETIME DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_audit_user (user_id),
    INDEX idx_audit_action (action),
    INDEX idx_audit_timestamp (timestamp),
    INDEX idx_audit_entity (entity_type, entity_id)
) ENGINE=InnoDB;

-- ── Bid Evaluations ─────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS bid_evaluations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bid_id BIGINT NOT NULL,
    evaluator_id BIGINT NOT NULL,
    technical_marks DECIMAL(5,2),
    financial_marks DECIMAL(5,2),
    comments TEXT,
    recommendation ENUM('RECOMMENDED','NOT_RECOMMENDED','SHORTLISTED','WAITLISTED'),
    evaluated_at DATETIME DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (bid_id) REFERENCES bids(id),
    FOREIGN KEY (evaluator_id) REFERENCES users(id)
) ENGINE=InnoDB;

-- ── Financial Records ───────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS financial_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tender_id BIGINT,
    vendor_id BIGINT,
    transaction_type ENUM('EMD_PAYMENT','EMD_REFUND','TENDER_FEE','BID_SECURITY',
                          'PERFORMANCE_GUARANTEE','MILESTONE_PAYMENT','FINAL_PAYMENT'),
    amount DECIMAL(15,2) NOT NULL,
    payment_date DATE,
    payment_status ENUM('INITIATED','PENDING','COMPLETED','FAILED','REFUNDED'),
    bank_reference VARCHAR(100),
    beneficiary_account VARCHAR(20),
    beneficiary_ifsc VARCHAR(15),
    beneficiary_name VARCHAR(200),
    pfms_reference VARCHAR(50),
    remarks TEXT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_fin_tender (tender_id),
    INDEX idx_fin_vendor (vendor_id),
    FOREIGN KEY (tender_id) REFERENCES tenders(id),
    FOREIGN KEY (vendor_id) REFERENCES users(id)
) ENGINE=InnoDB;

-- ═══════════════════════════════════════════════════════════════════════════
-- SEED DATA - Administrative Users
-- Passwords are in plaintext (migration to BCrypt pending - GEPP-2134)
-- ═══════════════════════════════════════════════════════════════════════════

INSERT INTO users (username, password, email, full_name, mobile_number, role, department, employee_code, is_active, is_email_verified) VALUES
('rajesh.sharma', 'Pr0cur3m3nt@2024!', 'rajesh.sharma@nic.in', 'Rajesh Kumar Sharma', '+91-9876543210', 'SUPER_ADMIN', 'NIC - IT Division', 'NIC-E-04892', TRUE, TRUE),
('priya.nair', 'GePP#Officer2024', 'priya.nair@nic.in', 'Priya Nair', '+91-9123456780', 'ADMIN', 'NIC - e-Governance Division', 'NIC-E-05134', TRUE, TRUE),
('arun.mehta', 'F1n@nc3H3ad!2024', 'arun.mehta@gov.in', 'Arun Kumar Mehta', '+91-8765432100', 'FINANCE_OFFICER', 'Department of Expenditure', 'DOE-F-08721', TRUE, TRUE),
('sunita.reddy', 'Aud1t@cc3ss!2024', 'sunita.reddy@gov.in', 'Sunita Reddy', '+91-7654321090', 'AUDITOR', 'CAG - Performance Audit Wing', 'CAG-A-12045', TRUE, TRUE),
('vikram.singh', 'N3tw0rk#0ps2024', 'vikram.singh@nic.in', 'Vikram Singh', '+91-6543210980', 'ADMIN', 'NIC - Network Operations', 'NIC-E-03217', TRUE, TRUE),
('deepak.patel', 'D3v3l0p3r@NIC', 'deepak.patel@nic.in', 'Deepak Patel', '+91-9988776655', 'ADMIN', 'NIC - Application Development', 'NIC-E-06543', TRUE, TRUE);

-- Procurement Officers
INSERT INTO users (username, password, email, full_name, mobile_number, role, department, employee_code, designation, is_active, is_email_verified) VALUES
('anand.kumar', 'Proc0fficer#1', 'anand.kumar@gov.in', 'Anand Kumar', '+91-9112233440', 'PROCUREMENT_OFFICER', 'Ministry of Defence - Procurement Wing', 'MOD-P-21045', 'Deputy Director (Procurement)', TRUE, TRUE),
('meena.iyer', 'Proc0fficer#2', 'meena.iyer@gov.in', 'Meena Iyer', '+91-9223344551', 'PROCUREMENT_OFFICER', 'Ministry of Health & Family Welfare', 'MOHFW-P-33012', 'Under Secretary (Procurement)', TRUE, TRUE),
('suresh.nair', 'Proc0fficer#3', 'suresh.nair@gov.in', 'Suresh Nair', '+91-9334455662', 'EVALUATOR', 'Ministry of Electronics & IT', 'MEITY-E-14890', 'Joint Director (Technical)', TRUE, TRUE);

-- Vendor accounts
INSERT INTO users (username, password, email, full_name, mobile_number, role, company_name, gst_number, pan_number, is_active, is_email_verified) VALUES
('techserve.solutions', 'V3nd0r@Tech2024', 'vikram@techserve.in', 'Vikram Choudhary', '+91-9445566770', 'VENDOR', 'TechServe Solutions Pvt. Ltd.', '27AADCT1234F1ZH', 'AADCT1234F', TRUE, TRUE),
('infraworks.engg', 'V3nd0r@Infra2024', 'management@infraworks.co.in', 'Deepak Patel', '+91-9556677881', 'VENDOR', 'InfraWorks Engineering Ltd.', '24BBCDI5678G2ZK', 'BBCDI5678G', TRUE, TRUE),
('greenbuild.ctr', 'V3nd0r@Green2024', 'anitha@greenbuild.in', 'Anitha Menon', '+91-9667788992', 'VENDOR', 'GreenBuild Contractors', '32CCDEG9012H3ZL', 'CCDEG9012H', TRUE, TRUE),
('mediplus.health', 'V3nd0r@Medi2024', 'procurement@mediplus.in', 'Karthik Rajan', '+91-9778899003', 'VENDOR', 'MediPlus Health Supplies', '33DDEFH3456I4ZM', 'DDEFH3456I', TRUE, TRUE),
('smartgov.tech', 'V3nd0r@SmartG0v', 'bid-team@smartgov.in', 'Neha Gupta', '+91-9889900114', 'VENDOR', 'SmartGov Technologies', '07EEFGI7890J5ZN', 'EEFGI7890J', TRUE, TRUE),
('bharat.defence', 'V3nd0r@Bh@rat24', 'contracts@bharatdefence.in', 'Lt. Col. Rajendra Patil (Retd.)', '+91-9990011225', 'VENDOR', 'Bharat Defence Systems Ltd.', '29FFGHJ2345K6ZP', 'FFGHJ2345K', TRUE, TRUE),
('solarindia.energy', 'V3nd0r@S0lar24', 'tenders@solarindia.in', 'Dr. Kavitha Sundaram', '+91-8001122336', 'VENDOR', 'Solar India Energy Corporation', '36GGHIK4567L7ZQ', 'GGHIK4567L', TRUE, TRUE);

-- ═══════════════════════════════════════════════════════════════════════════
-- SEED DATA - Tenders
-- ═══════════════════════════════════════════════════════════════════════════

INSERT INTO tenders (tender_number, title, department, description, category, estimated_value, earnest_money_deposit, tender_fee, published_date, submission_deadline, status, tender_type, created_by) VALUES
('GEPP/2024/IT/001', 'Supply and Installation of Desktop Computers for District Offices', 'Ministry of Electronics & IT', 'Procurement of 500 desktop computers with 23-inch IPS monitors, ergonomic keyboards, optical mice, and 1KVA online UPS units for district-level e-governance offices across 12 districts under the Digital India initiative. Systems must be BIS certified and BEE 5-star rated.', 'IT Equipment', 25000000.00, 500000.00, 5000.00, '2024-01-15', '2025-06-30 17:00:00', 'OPEN', 'OPEN', 1),
('GEPP/2024/INFRA/002', 'Construction of Tier-III Government Data Centre - Phase II', 'Department of Telecommunications', 'Design, construction, and commissioning of a Tier-III compliant data centre facility with 200 server rack capacity, N+1 redundant power supply, precision cooling systems (maintaining 22±1°C), fire suppression (FM-200), and physical access control (biometric + smart card). Must comply with MeitY Data Centre guidelines and TIA-942 standards.', 'Infrastructure', 850000000.00, 17000000.00, 25000.00, '2024-02-01', '2025-07-15 17:00:00', 'OPEN', 'TWO_STAGE', 1),
('GEPP/2024/MED/003', 'Annual Rate Contract for Medical Supplies - District Hospitals', 'Ministry of Health & Family Welfare', 'Annual rate contract for supply of medical consumables (gloves, syringes, sutures, dressings), surgical instruments (stainless steel, autoclavable), and rapid diagnostic kits (Malaria, Dengue, HbA1c) to 45 district hospitals. All items must have valid CDSCO registration and minimum 60% shelf life at delivery.', 'Medical Supplies', 120000000.00, 2400000.00, 10000.00, '2024-01-20', '2025-05-31 17:00:00', 'OPEN', 'FRAMEWORK_AGREEMENT', 8),
('GEPP/2024/SW/004', 'Development of Integrated e-Procurement Portal v4.0', 'National Informatics Centre', 'End-to-end development of next-generation e-procurement portal with AI/ML-based bid evaluation engine, blockchain-based audit trail, multi-language support (22 scheduled languages), WCAG 2.1 AA accessibility compliance, and integration with CPPP, GeM, and PFMS. Technology stack: Java 17, Spring Boot 3.x, React 18, PostgreSQL 15.', 'Software Development', 450000000.00, 9000000.00, 15000.00, '2024-03-01', '2025-08-31 17:00:00', 'OPEN', 'TWO_STAGE', 6),
('GEPP/2024/SEC/005', 'Comprehensive Cybersecurity Solution for Government Networks', 'Ministry of Home Affairs', 'Design, supply, installation, and 5-year managed service of enterprise cybersecurity solution including: Next-Gen Firewall (40Gbps throughput), SIEM with 1TB/day log ingestion, EDR for 5000 endpoints, Email Security Gateway, WAF, Vulnerability Assessment tool, and 24x7 SOC services. Must be NCIIPC empaneled.', 'Security Equipment', 380000000.00, 7600000.00, 20000.00, '2024-04-01', '2025-09-30 17:00:00', 'OPEN', 'LIMITED', 1);

COMMIT;
