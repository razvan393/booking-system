-- Sample data for the LOCAL dev database (compose.yaml). Not a Flyway migration: never runs in tests or prod.
-- Safe to re-run: existing rows are skipped.
-- Run with:  docker compose exec -T postgres psql -U booking -d booking < scripts/local-seed.sql

INSERT INTO users (email, password_hash, first_name, last_name, role)
VALUES ('ana@salon.example', 'not-a-real-hash', 'Ana', 'Pop', 'PROVIDER'),
       ('ion@example.com', 'not-a-real-hash', 'Ion', 'Ionescu', 'CUSTOMER')
ON CONFLICT (email) DO NOTHING;

INSERT INTO providers (user_id, business_name, description)
SELECT id, 'Salon Ana', 'Hair salon in Bucharest'
FROM users WHERE email = 'ana@salon.example'
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO provider_staff (provider_id, user_id, staff_role)
SELECT p.id, p.user_id, 'OWNER'
FROM providers p JOIN users u ON u.id = p.user_id
WHERE u.email = 'ana@salon.example'
ON CONFLICT (provider_id, user_id) DO NOTHING;

INSERT INTO services (provider_id, name, description, duration_minutes, price, active)
SELECT p.id, s.name, s.description, s.duration, s.price, s.active
FROM providers p
JOIN users u ON u.id = p.user_id AND u.email = 'ana@salon.example'
CROSS JOIN (VALUES ('Haircut', 'Wash, cut and style', 60, 80.00, TRUE),
                   ('Coloring', 'Full color with toner', 120, 250.00, TRUE),
                   ('Beard trim', NULL, 30, 40.00, FALSE)) AS s(name, description, duration, price, active)
WHERE NOT EXISTS (SELECT 1 FROM services x WHERE x.provider_id = p.id AND x.name = s.name);

SELECT p.id AS provider_id, p.business_name, s.name, s.active
FROM providers p JOIN services s ON s.provider_id = p.id
ORDER BY p.id, s.name;
