INSERT INTO organizations (id, name, code, status)
VALUES (1, 'FinAgent演示组织', 'FINAGENT_DEMO', 'ACTIVE');

INSERT INTO roles (id, code, name, description)
VALUES
    (1, 'ADMIN', '系统管理员', '拥有演示环境全部权限'),
    (2, 'AUDITOR', '财务审核员', '上传文件并创建和查看审核任务'),
    (3, 'REVIEWER', '人工复核员', '查看审核任务并处理人工复核');

INSERT INTO permissions (id, code, name, description)
VALUES
    (1, 'file:upload', '上传财务文件', '上传新文件或创建不可变文件版本'),
    (2, 'file:read', '查看财务文件', '查看组织内文件及版本元数据'),
    (3, 'audit:create', '创建审核任务', '基于文件版本创建审核任务'),
    (4, 'audit:read', '查看审核任务', '查看任务、状态和执行历史'),
    (5, 'audit:review', '人工复核', '处理高风险任务的人工复核'),
    (6, 'admin:user', '用户管理', '管理用户、角色和权限');

INSERT INTO role_permissions (role_id, permission_id)
SELECT 1, id FROM permissions;

INSERT INTO role_permissions (role_id, permission_id)
VALUES
    (2, 1), (2, 2), (2, 3), (2, 4),
    (3, 2), (3, 4), (3, 5);

