\set ON_ERROR_STOP on
BEGIN;

-- Fixed synthetic identities and catalogue for the portfolio project. The seed
-- is insert-only and refuses any database other than its dedicated demo schema.
DO $portfolio$
DECLARE
    customer_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000001';
    owner_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000002';
    driver_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000003';
    admin_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000004';
    application_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000101';
    restaurant_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000201';
    garden_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000301';
    river_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000302';
    menu_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000401';
    bowls_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000501';
    sides_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000502';
    bowl_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000601';
    city_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000701';
    zone_id CONSTANT uuid := 'd0000000-0000-4000-8000-000000000801';
    demo_hash CONSTANT text := '{bcrypt}$2a$12$iCmsgZLtlQ0ZWKHS78371eeHacg9LL0uADIlIwhO.YS9AvKQ8yE1m';
BEGIN
    IF current_database() <> 'tayyar_portfolio' OR current_user <> 'tayyar_portfolio_migrator' THEN
        RAISE EXCEPTION 'The portfolio seed requires its dedicated database and migration role';
    END IF;
    IF EXISTS (SELECT 1 FROM users WHERE id = admin_id AND email = 'admin@portfolio.example.test') THEN
        RAISE NOTICE 'Portfolio fixture already present. Keeping all existing demo records.';
        RETURN;
    END IF;
    IF EXISTS (SELECT 1 FROM users) OR EXISTS (SELECT 1 FROM restaurants) THEN
        RAISE EXCEPTION 'Refusing to seed a nonempty database without the portfolio marker';
    END IF;

    INSERT INTO users(id, full_name, email, password_hash, status, email_verified_at, created_at, updated_at)
    VALUES
      (customer_id, 'Mona Demo', 'customer@portfolio.example.test', demo_hash, 'ACTIVE', now(), now(), now()),
      (owner_id, 'Nile Kitchen Owner', 'owner@portfolio.example.test', demo_hash, 'ACTIVE', now(), now(), now()),
      (driver_id, 'Omar Demo', 'driver@portfolio.example.test', demo_hash, 'ACTIVE', now(), now(), now()),
      (admin_id, 'Portfolio Administrator', 'admin@portfolio.example.test', demo_hash, 'ACTIVE', now(), now(), now());

    INSERT INTO user_roles(user_id, role_name) VALUES
      (customer_id, 'CUSTOMER'), (owner_id, 'RESTAURANT_OWNER'),
      (driver_id, 'DRIVER'), (admin_id, 'ADMIN');

    INSERT INTO restaurant_applications(id, applicant_id, status, current_revision, created_at, updated_at)
    VALUES (application_id, owner_id, 'APPROVED', 1, now(), now());
    INSERT INTO application_submissions(application_id, revision, name, description, submitted_at)
    VALUES (application_id, 1, 'Nile Kitchen', 'Fictional Cairo kitchen for the Tayyar portfolio demonstration.', now());
    INSERT INTO restaurants(id, application_id, name, description, status, created_at, updated_at)
    VALUES (restaurant_id, application_id, 'Nile Kitchen', 'Fresh bowls and Egyptian-inspired sides. Synthetic demo catalogue.', 'ACTIVE', now(), now());
    INSERT INTO restaurant_memberships(restaurant_id, user_id, membership_type, created_at)
    VALUES (restaurant_id, owner_id, 'OWNER', now());
    INSERT INTO application_decisions(application_id, revision, reviewer_id, outcome, reason, restaurant_id, decided_at)
    VALUES (application_id, 1, admin_id, 'APPROVED', 'Synthetic portfolio fixture', restaurant_id, now());

    INSERT INTO branches(id, restaurant_id, name, address_line1, city, country_code, phone, timezone,
                         delivery_model, status, paused, created_at, updated_at)
    VALUES
      (garden_id, restaurant_id, 'Garden Counter', '1 Fictional Garden Street', 'Cairo', 'EG',
       '+201000000001', 'Africa/Cairo', 'TAYYAR_DELIVERY', 'ACTIVE', false, now(), now()),
      (river_id, restaurant_id, 'River Counter', '2 Fictional River Street', 'Cairo', 'EG',
       '+201000000002', 'Africa/Cairo', 'TAYYAR_DELIVERY', 'ACTIVE', false, now(), now());
    INSERT INTO branch_opening_hours(branch_id, weekday, opens_at, closes_at)
    SELECT branch_id, day, TIME '00:00', TIME '23:59'
    FROM (VALUES (garden_id), (river_id)) branches(branch_id)
    CROSS JOIN generate_series(1, 7) day;

    INSERT INTO restaurant_menus(id, restaurant_id, name, active, currency, created_at, updated_at)
    VALUES (menu_id, restaurant_id, 'Nile Kitchen Menu', true, 'EGP', now(), now());
    INSERT INTO menu_categories(id, menu_id, restaurant_id, name, description, active, position, created_at, updated_at)
    VALUES
      (bowls_id, menu_id, restaurant_id, 'Bowls', 'Fresh, filling meals', true, 0, now(), now()),
      (sides_id, menu_id, restaurant_id, 'Sides and drinks', 'Complete the meal', true, 1, now(), now());
    INSERT INTO menu_items(id, category_id, restaurant_id, name, description, base_price, active, available, position, created_at, updated_at)
    VALUES
      (bowl_id, bowls_id, restaurant_id, 'Garden Chicken Bowl', 'Rice, grilled chicken and vegetables', 125, true, true, 0, now(), now()),
      ('d0000000-0000-4000-8000-000000000602', bowls_id, restaurant_id, 'Koshari Bowl', 'Rice, lentils, pasta and tomato sauce', 95, true, true, 1, now(), now()),
      ('d0000000-0000-4000-8000-000000000603', sides_id, restaurant_id, 'Courtyard Salad', 'Cucumber, tomato and lemon', 45, true, true, 0, now(), now()),
      ('d0000000-0000-4000-8000-000000000604', sides_id, restaurant_id, 'Hibiscus Cooler', 'Chilled hibiscus drink', 30, true, true, 1, now(), now());
    INSERT INTO branch_menu_item_overrides(branch_id, item_id, restaurant_id, price, created_at, updated_at)
    VALUES (river_id, bowl_id, restaurant_id, 135, now(), now());

    INSERT INTO cities(id, name, active, created_at, updated_at)
    VALUES (city_id, 'Cairo', true, now(), now());
    INSERT INTO delivery_zones(id, city_id, name, active, created_at, updated_at)
    VALUES (zone_id, city_id, 'Portfolio Central', true, now(), now());
    INSERT INTO branch_delivery_zones(id, branch_id, delivery_zone_id, delivery_fee, minimum_order,
                                      eta_min_minutes, eta_max_minutes, enabled, created_at, updated_at)
    VALUES
      ('d0000000-0000-4000-8000-000000000811', garden_id, zone_id, 20, 80, 25, 40, true, now(), now()),
      ('d0000000-0000-4000-8000-000000000812', river_id, zone_id, 25, 80, 30, 45, true, now(), now());
    INSERT INTO customer_addresses(id, user_id, label, street, building, city, country_code,
                                   is_default, delivery_zone_id, created_at, updated_at)
    VALUES ('d0000000-0000-4000-8000-000000000901', customer_id, 'Demo home', 'Fictional Demo Street',
            '12', 'Cairo', 'EG', true, zone_id, now(), now());

    INSERT INTO promotions(id, restaurant_id, code, name, discount_type, percentage_value,
                           minimum_merchandise_subtotal, maximum_discount, active,
                           total_usage_limit, per_customer_usage_limit, created_at, updated_at)
    VALUES ('d0000000-0000-4000-8000-000000000951', restaurant_id, 'DEMO10', 'Portfolio ten percent',
            'PERCENTAGE', 10, 80, 30, true, 100, 10, now(), now());

    INSERT INTO driver_profiles(user_id, state, created_at, updated_at)
    VALUES (driver_id, 'AVAILABLE', now(), now());
    INSERT INTO driver_state_history(id, driver_id, previous_state, new_state, actor_id, reason, occurred_at)
    VALUES ('d0000000-0000-4000-8000-000000000971', driver_id, NULL, 'AVAILABLE', admin_id, 'Synthetic fixture', now());
END
$portfolio$;

COMMIT;
