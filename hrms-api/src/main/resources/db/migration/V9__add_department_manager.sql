ALTER TABLE departments
    ADD COLUMN manager_id UUID REFERENCES employees (employee_id) ON DELETE SET NULL;

CREATE INDEX idx_departments_manager ON departments (manager_id) WHERE manager_id IS NOT NULL;
