-- Executed by the official PostgreSQL image only for a new portfolio volume.
-- The separate migration and application identities mirror the local developer stack.
\set ON_ERROR_STOP on
CREATE ROLE tayyar_portfolio_migrator LOGIN PASSWORD 'portfolio-only-migrate';
CREATE ROLE tayyar_portfolio_app LOGIN PASSWORD 'portfolio-only-runtime';
CREATE DATABASE tayyar_portfolio OWNER tayyar_portfolio_migrator;
REVOKE ALL ON DATABASE tayyar_portfolio FROM PUBLIC;
GRANT CONNECT ON DATABASE tayyar_portfolio TO tayyar_portfolio_app;
\connect tayyar_portfolio
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO tayyar_portfolio_migrator;
GRANT USAGE ON SCHEMA public TO tayyar_portfolio_app;
ALTER DEFAULT PRIVILEGES FOR ROLE tayyar_portfolio_migrator IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO tayyar_portfolio_app;
ALTER DEFAULT PRIVILEGES FOR ROLE tayyar_portfolio_migrator IN SCHEMA public
    GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO tayyar_portfolio_app;
