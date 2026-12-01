-- Business identity and branding for this catalog instance.
-- A single instance is expected to hold exactly one row: it represents
-- "who this deployment belongs to" (name, logo, WhatsApp number, colors).
-- Cloning the template for a new business means seeding a new database
-- with its own row here -- never editing code.
CREATE TABLE business_config
(
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    name            VARCHAR(120)  NOT NULL,
    logo_url        VARCHAR(500)  NULL,
    whatsapp_number VARCHAR(20)   NOT NULL COMMENT 'International format, digits only, e.g. 5493624123456',
    currency        VARCHAR(3)    NOT NULL DEFAULT 'ARS' COMMENT 'ISO 4217 currency code',
    primary_color   VARCHAR(7)    NOT NULL DEFAULT '#000000' COMMENT 'Hex color, e.g. #1E88E5',
    welcome_text    VARCHAR(500)  NULL,
    created_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
