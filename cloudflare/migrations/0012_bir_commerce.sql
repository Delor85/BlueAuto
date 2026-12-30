-- Additive. Rooms are resolved from the authenticated node, never from a caller-supplied ID.
CREATE TABLE IF NOT EXISTS bir_rooms (
  parent TEXT PRIMARY KEY REFERENCES nodes(node_code),
  link TEXT NOT NULL DEFAULT ''
);
CREATE TABLE IF NOT EXISTS bir_posts (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  room TEXT NOT NULL REFERENCES nodes(node_code),
  author TEXT NOT NULL REFERENCES nodes(node_code),
  request_key TEXT NOT NULL,
  message TEXT NOT NULL CHECK(length(message) BETWEEN 1 AND 700),
  posted_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  hidden_by TEXT REFERENCES nodes(node_code),
  UNIQUE(author,request_key)
);
CREATE INDEX IF NOT EXISTS bir_posts_room ON bir_posts(room,id);
CREATE TABLE IF NOT EXISTS bir_allocations (
  node_code TEXT PRIMARY KEY REFERENCES nodes(node_code),
  manager TEXT NOT NULL REFERENCES nodes(node_code),
  assignee TEXT NOT NULL DEFAULT '',
  zone TEXT NOT NULL DEFAULT '',
  changed_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
