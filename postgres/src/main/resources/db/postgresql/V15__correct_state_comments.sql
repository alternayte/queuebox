-- The state column comments of V1 and V2 drifted from the states the repositories write. V1 named
-- a `failed` outbox state that no code writes, and V2 left out the `dead` inbox state. A released
-- migration never changes, so this file sets the comments again. The site page
-- concepts/how-queuebox-works.mdx owns the state sets.
COMMENT ON COLUMN outbox.state IS 'Message state: pending, processing, sent, dead';
COMMENT ON COLUMN inbox.state IS 'Message state: pending, processing, processed, dead';
