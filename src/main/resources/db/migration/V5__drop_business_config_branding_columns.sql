-- primary_color and welcome_text are no longer configurable: the admin
-- panel doesn't expose them, and the storefront's brand color is now a
-- fixed template value in the frontend's CSS instead of a per-business
-- setting. Dropped outright rather than left unused, per decision.
ALTER TABLE business_config
    DROP COLUMN primary_color,
    DROP COLUMN welcome_text;
