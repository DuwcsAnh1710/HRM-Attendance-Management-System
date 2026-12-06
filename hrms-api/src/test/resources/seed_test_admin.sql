-- Test-admin seed for hrms_test_db (CI + local).
-- Hash is BCrypt cost 10 of 'Admin@12345' — a well-known TEST-ONLY password,
-- valid solely against the disposable test database. Never use in production.
INSERT INTO employees (employee_id, employee_code, full_name, email, password_hash, hire_date, status, created_at, updated_at)
SELECT gen_random_uuid(), 'EMP_ADMIN', 'Test Admin', 'test-admin@hrms.local',
       '$2a$10$Nhw7z/nUUUeppXiE3cxEZO3issrfCNl/ridyZfmeS80IGNoNr4NR2',
       CURRENT_DATE, 'ACTIVE', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM employees WHERE lower(email) = 'test-admin@hrms.local');

INSERT INTO employee_roles (employee_id, role_id, assigned_at)
SELECT e.employee_id, r.role_id, NOW()
FROM employees e, roles r
WHERE LOWER(e.email) = 'test-admin@hrms.local' AND r.role_code = 'ADMIN'
  AND NOT EXISTS (SELECT 1 FROM employee_roles er
                  WHERE er.employee_id = e.employee_id AND er.role_id = r.role_id);
