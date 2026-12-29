-- AgencyOS Phase 0 Reference Seed Migration
-- ONLY seeds system roles, permissions, role_permissions mappings, and default expense categories.
-- ZERO demo, sample, or fake business records are inserted.

BEGIN;

-- 1. System Roles (7)
INSERT INTO roles (code, name, description, is_system) VALUES
    ('owner', 'Owner', 'Unrestricted agency-wide control including ownership transfer and security.', TRUE),
    ('administrator', 'Administrator', 'Full operational access except ownership transfer, Owner accounts, security, and financial settings.', TRUE),
    ('project_manager', 'Project Manager', 'Full control of managed projects, milestones, tasks, members, and files. No agency finance.', TRUE),
    ('team_leader', 'Team Leader', 'Tasks, workload, and review for their own team only.', TRUE),
    ('employee', 'Employee', 'Assigned leads, clients, projects, and tasks; own profile, attendance, and leave.', TRUE),
    ('accountant', 'Accountant', 'Invoices, payments, expenses, financial reports/settings, limited client details, view projects.', TRUE),
    ('client', 'Client', 'Client portal scope only: own projects, milestones, deliverables, invoices, receipts, messages, and client-visible tasks.', TRUE)
ON CONFLICT (code) DO NOTHING;

-- 2. Granular Permissions (module.action)
INSERT INTO permissions (code, module, description) VALUES
    ('users.manage_owners', 'security', 'Manage Owner accounts and transfer agency ownership'),
    ('settings.security', 'security', 'Manage security, authentication, and RBAC settings'),
    ('settings.finance', 'finance', 'Manage GST, invoice prefix, and financial settings'),
    ('settings.agency', 'settings', 'View and edit general agency profile settings'),
    ('users.invite', 'users', 'Invite new staff or client users'),
    ('users.view', 'users', 'View agency user directory'),
    ('audit_logs.view', 'security', 'Inspect system audit trail'),
    ('leads.read', 'leads', 'View leads within allowed ownership scope'),
    ('leads.write', 'leads', 'Create and update leads within allowed ownership scope'),
    ('clients.read', 'clients', 'View clients within allowed scope'),
    ('clients.read_limited', 'clients', 'View limited billing details of clients'),
    ('clients.write', 'clients', 'Create and update client records'),
    ('projects.read', 'projects', 'View projects within allowed ownership scope'),
    ('projects.write', 'projects', 'Create and update projects within allowed ownership scope'),
    ('projects.manage_members', 'projects', 'Add or remove members on managed projects'),
    ('milestones.manage', 'projects', 'Create and update milestones and deliverables'),
    ('tasks.read', 'tasks', 'View tasks within allowed scope'),
    ('tasks.write', 'tasks', 'Create, assign, and update tasks within allowed scope'),
    ('tasks.review', 'tasks', 'Review team tasks and workload'),
    ('employees.read', 'employees', 'View employee records'),
    ('employees.write', 'employees', 'Create and update employee profiles'),
    ('attendance.self', 'attendance', 'Record and view own attendance, breaks, and leave requests'),
    ('attendance.manage', 'attendance', 'View and approve team/agency attendance and leave'),
    ('events.read', 'calendar', 'View calendar events within allowed scope'),
    ('events.write', 'calendar', 'Create and update calendar events'),
    ('invoices.read', 'finance', 'View invoices within allowed scope'),
    ('invoices.write', 'finance', 'Create drafts, issue invoices, and issue cancellations/credit notes'),
    ('payments.manage', 'finance', 'Record payments and issue refunds'),
    ('expenses.manage', 'finance', 'Record, approve, and void agency expenses'),
    ('reports.finance', 'reports', 'View agency financial and GST reports'),
    ('reports.operations', 'reports', 'View operational, project, and workload reports'),
    ('documents.read', 'documents', 'View and download permitted documents'),
    ('documents.write', 'documents', 'Upload and version documents within allowed scope'),
    ('messages.use', 'messages', 'Participate in permitted conversations'),
    ('portal.access', 'portal', 'Access strictly scoped client portal endpoints')
ON CONFLICT (code) DO NOTHING;

-- 3. Role -> Permission Mappings
-- Owner: all permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.code = 'owner'
ON CONFLICT DO NOTHING;

-- Administrator: everything except manage_owners, settings.security, settings.finance
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.code = 'administrator'
  AND p.code NOT IN ('users.manage_owners', 'settings.security', 'settings.finance', 'portal.access')
ON CONFLICT DO NOTHING;

-- Project Manager: managed projects, tasks, members, milestones, docs, messages, self attendance, limited operational view
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'leads.read', 'clients.read_limited', 'projects.read', 'projects.write',
    'projects.manage_members', 'milestones.manage', 'tasks.read', 'tasks.write',
    'tasks.review', 'attendance.self', 'events.read', 'events.write',
    'reports.operations', 'documents.read', 'documents.write', 'messages.use'
)
WHERE r.code = 'project_manager'
ON CONFLICT DO NOTHING;

-- Team Leader: own team tasks, workload, review, self attendance, projects read
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'projects.read', 'tasks.read', 'tasks.write', 'tasks.review',
    'attendance.self', 'events.read', 'reports.operations',
    'documents.read', 'messages.use'
)
WHERE r.code = 'team_leader'
ON CONFLICT DO NOTHING;

-- Employee: assigned leads/clients/projects/tasks, self attendance/leave, docs, messages
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'leads.read', 'leads.write', 'clients.read', 'projects.read',
    'tasks.read', 'tasks.write', 'attendance.self', 'events.read',
    'documents.read', 'documents.write', 'messages.use'
)
WHERE r.code = 'employee'
ON CONFLICT DO NOTHING;

-- Accountant: finance, GST settings, limited clients, view projects, self attendance
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'settings.finance', 'clients.read_limited', 'projects.read',
    'invoices.read', 'invoices.write', 'payments.manage', 'expenses.manage',
    'reports.finance', 'attendance.self', 'documents.read', 'documents.write',
    'messages.use'
)
WHERE r.code = 'accountant'
ON CONFLICT DO NOTHING;

-- Client: client portal scope ONLY
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'portal.access', 'projects.read', 'tasks.read', 'invoices.read',
    'documents.read', 'messages.use'
)
WHERE r.code = 'client'
ON CONFLICT DO NOTHING;

-- 4. Default Expense Categories (reference data only, no expenses created)
INSERT INTO expense_categories (code, name, description, is_default) VALUES
    ('software_saas', 'Software & SaaS', 'Cloud tools, design subscriptions, and productivity licenses', TRUE),
    ('cloud_hosting', 'Cloud & Hosting', 'Servers, domains, databases, and object storage fees', TRUE),
    ('payroll_contractors', 'Payroll & Contractors', 'Freelancer fees, retainers, and contractor payouts', TRUE),
    ('marketing_ads', 'Marketing & Ads', 'Paid acquisition, campaigns, and agency promotion', TRUE),
    ('office_operations', 'Office & Operations', 'Rent, utilities, internet, and workspace supplies', TRUE),
    ('travel_client', 'Travel & Client Meetings', 'Business travel, lodging, and client meeting expenses', TRUE),
    ('legal_accounting', 'Legal & Accounting', 'CA filings, GST compliance, legal and audit retainers', TRUE),
    ('hardware_equipment', 'Hardware & Equipment', 'Laptops, monitors, peripherals, and repairs', TRUE)
ON CONFLICT (code) DO NOTHING;

COMMIT;
