INSERT INTO role_permissions (role_id, permission_id)
SELECT r.role_id, p.permission_id
FROM roles r
JOIN permissions p ON p.permission_code = 'BIOMETRIC_WRITE'
WHERE r.role_code = 'HR'
ON CONFLICT (role_id, permission_id) DO NOTHING;
