-- Database.java runs these statements at startup. SQLite stores all three
-- tables in one local database file. Java creates the default users so each
-- password is hashed with its own random salt before it is saved.

-- Each account has a role. The username and email are unique.
CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    role TEXT NOT NULL CHECK (role IN ('student', 'company', 'admin')),
    name TEXT NOT NULL,
    username TEXT NOT NULL UNIQUE COLLATE NOCASE,
    email TEXT NOT NULL UNIQUE COLLATE NOCASE,
    password_hash TEXT NOT NULL,
    password_salt TEXT NOT NULL,
    phone TEXT NOT NULL DEFAULT '',
    location TEXT NOT NULL DEFAULT '',
    school TEXT NOT NULL DEFAULT '',
    course TEXT NOT NULL DEFAULT '',
    target_hours INTEGER NOT NULL DEFAULT 0 CHECK (target_hours >= 0),
    website TEXT NOT NULL DEFAULT '',
    bio TEXT NOT NULL DEFAULT '',
    photo TEXT NOT NULL DEFAULT '',
    placed INTEGER NOT NULL DEFAULT 0 CHECK (placed IN (0, 1))
);

-- company_id links an opening to the company account that posted it.
CREATE TABLE IF NOT EXISTS openings (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    company_id INTEGER NOT NULL REFERENCES users(id),
    title TEXT NOT NULL,
    category TEXT NOT NULL,
    location TEXT NOT NULL,
    mode TEXT NOT NULL CHECK (mode IN ('On-site', 'Hybrid', 'Remote')),
    slots INTEGER NOT NULL CHECK (slots > 0),
    required_hours INTEGER NOT NULL CHECK (required_hours > 0),
    allowance TEXT NOT NULL DEFAULT '',
    deadline TEXT NOT NULL DEFAULT '',
    description TEXT NOT NULL,
    requirements TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'Open' CHECK (status IN ('Open', 'Closed'))
);

-- Each application connects a student to a specific opening. The UNIQUE rule
-- prevents a student from applying twice to the same opening.
CREATE TABLE IF NOT EXISTS applications (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    opening_id INTEGER NOT NULL REFERENCES openings(id),
    student_id INTEGER NOT NULL REFERENCES users(id),
    message TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'Pending'
        CHECK (status IN ('Pending', 'Accepted', 'Rejected', 'Cancelled')),
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (opening_id, student_id)
);

CREATE INDEX IF NOT EXISTS company_openings ON openings (company_id);
CREATE INDEX IF NOT EXISTS student_applications ON applications (student_id);

-- Even if two company windows accept at the same time, SQLite allows only
-- one Accepted row per student. Java also updates the student's placed flag.
CREATE UNIQUE INDEX IF NOT EXISTS one_placement_per_student
    ON applications (student_id) WHERE status = 'Accepted';
