import { execFileSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { URL } from 'node:url';

const PORT = Number(process.env.APP_PORT || process.env.DEFAULT_APP_PORT || 3000);
const ROOT_DIR = process.cwd();
const DB_PATH = path.join(ROOT_DIR, 'rideshare-web.db');
const JWT_SECRET = process.env.JWT_SECRET || crypto.randomBytes(32).toString('hex');

type UserRole = 'rider' | 'driver' | 'admin';

interface AuthUserPayload {
  id: number;
  role: UserRole;
  email: string;
}

interface SimulatedEmail {
  id: number;
  recipient: string;
  subject: string;
  code: string;
  body_preview: string;
  sent_at: string;
  is_read: boolean;
}

const emailInbox: SimulatedEmail[] = [];

// ==========================================
// CRYPTO & SECURITY HELPERS
// ==========================================
function hashSecret(secret: string): string {
  const salt = crypto.randomBytes(16).toString('hex');
  const derived = crypto.scryptSync(secret, salt, 32).toString('hex');
  return `${salt}:${derived}`;
}

function verifySecret(secret: string, stored: string): boolean {
  const parts = stored.split(':');
  if (parts.length !== 2) return false;
  const [salt, expectedHex] = parts;
  if (!salt || !expectedHex) return false;
  try {
    const candidate = crypto.scryptSync(secret, salt, 32);
    const expected = Buffer.from(expectedHex, 'hex');
    if (candidate.length !== expected.length) return false;
    return crypto.timingSafeEqual(candidate, expected);
  } catch {
    return false;
  }
}

function base64UrlEncode(input: string | Buffer): string {
  return Buffer.from(input)
    .toString('base64')
    .replace(/=/g, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
}

function signJwt(payload: AuthUserPayload): string {
  const header = base64UrlEncode(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const exp = Math.floor(Date.now() / 1000) + 7 * 24 * 60 * 60;
  const body = base64UrlEncode(JSON.stringify({ ...payload, exp }));
  const sig = base64UrlEncode(
    crypto.createHmac('sha256', JWT_SECRET).update(`${header}.${body}`).digest(),
  );
  return `${header}.${body}.${sig}`;
}

function verifyJwt(token: string): AuthUserPayload | null {
  const parts = token.split('.');
  if (parts.length !== 3) return null;
  const [header, body, sig] = parts;
  const expectedSig = base64UrlEncode(
    crypto.createHmac('sha256', JWT_SECRET).update(`${header}.${body}`).digest(),
  );
  const sigBuf = Buffer.from(sig);
  const expectedBuf = Buffer.from(expectedSig);
  if (sigBuf.length !== expectedBuf.length || !crypto.timingSafeEqual(sigBuf, expectedBuf)) {
    return null;
  }
  try {
    const decoded = JSON.parse(Buffer.from(body, 'base64url').toString('utf8')) as AuthUserPayload & {
      exp?: number;
    };
    if (decoded.exp && decoded.exp < Math.floor(Date.now() / 1000)) {
      return null;
    }
    return { id: decoded.id, role: decoded.role, email: decoded.email };
  } catch {
    return null;
  }
}

function generateSixDigitOtp(): string {
  return String(crypto.randomInt(100000, 1000000));
}

function generateFourDigitPin(): string {
  return String(crypto.randomInt(1000, 10000));
}

// ==========================================
// SQLITE DATABASE SCHEMA & SEEDING
// ==========================================
const db = new DatabaseSync(DB_PATH);
db.exec('PRAGMA foreign_keys = ON;');
db.exec(`
  CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    full_name TEXT NOT NULL,
    email TEXT NOT NULL UNIQUE,
    phone TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    role TEXT NOT NULL DEFAULT 'rider' CHECK (role IN ('rider', 'driver', 'admin')),
    is_email_verified INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL DEFAULT (datetime('now'))
  );

  CREATE TABLE IF NOT EXISTS email_verifications (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    email TEXT NOT NULL,
    code_hash TEXT NOT NULL,
    expires_at INTEGER NOT NULL,
    is_used INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL DEFAULT (datetime('now')),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
  );

  CREATE TABLE IF NOT EXISTS driver_profiles (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL UNIQUE,
    physical_address TEXT NOT NULL,
    emergency_contact_name TEXT NOT NULL,
    emergency_contact_phone TEXT NOT NULL,
    id_type TEXT NOT NULL CHECK (id_type IN ('national_id', 'passport')),
    id_number TEXT NOT NULL,
    license_number TEXT NOT NULL,
    application_status TEXT NOT NULL DEFAULT 'pending' CHECK (application_status IN ('pending', 'approved', 'rejected')),
    review_notes TEXT,
    submitted_at TEXT NOT NULL DEFAULT (datetime('now')),
    reviewed_at TEXT,
    reviewed_by INTEGER,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (reviewed_by) REFERENCES users(id) ON DELETE SET NULL
  );

  CREATE TABLE IF NOT EXISTS vehicles (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    driver_profile_id INTEGER NOT NULL UNIQUE,
    make TEXT NOT NULL,
    model TEXT NOT NULL,
    production_year INTEGER NOT NULL,
    color TEXT NOT NULL,
    seating_capacity INTEGER NOT NULL,
    license_plate TEXT NOT NULL UNIQUE,
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE CASCADE
  );

  CREATE TABLE IF NOT EXISTS driver_documents (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    driver_profile_id INTEGER NOT NULL,
    document_type TEXT NOT NULL CHECK (
      document_type IN (
        'identity_photo',
        'drivers_license_front',
        'drivers_license_back',
        'vehicle_logbook',
        'vehicle_insurance',
        'driver_photo',
        'vehicle_photo'
      )
    ),
    file_url TEXT NOT NULL,
    uploaded_at TEXT NOT NULL DEFAULT (datetime('now')),
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE CASCADE
  );

  CREATE TABLE IF NOT EXISTS saved_locations (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    label TEXT NOT NULL,
    address TEXT NOT NULL,
    latitude REAL,
    longitude REAL,
    created_at TEXT NOT NULL DEFAULT (datetime('now')),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
  );

  CREATE TABLE IF NOT EXISTS rides (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    rider_id INTEGER NOT NULL,
    driver_profile_id INTEGER,
    pickup_address TEXT NOT NULL,
    dropoff_address TEXT NOT NULL,
    pickup_lat REAL,
    pickup_lng REAL,
    dropoff_lat REAL,
    dropoff_lng REAL,
    proposed_fare REAL NOT NULL,
    final_agreed_fare REAL,
    boarding_pin TEXT,
    status TEXT NOT NULL DEFAULT 'searching' CHECK (status IN ('searching', 'accepted', 'in_transit', 'completed', 'cancelled')),
    created_at TEXT NOT NULL DEFAULT (datetime('now')),
    started_at TEXT,
    completed_at TEXT,
    FOREIGN KEY (rider_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE SET NULL
  );

  CREATE TABLE IF NOT EXISTS ride_bids (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ride_id INTEGER NOT NULL,
    driver_profile_id INTEGER NOT NULL,
    bid_amount REAL NOT NULL,
    notes TEXT,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'rejected')),
    created_at TEXT NOT NULL DEFAULT (datetime('now')),
    FOREIGN KEY (ride_id) REFERENCES rides(id) ON DELETE CASCADE,
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE CASCADE
  );

  CREATE TABLE IF NOT EXISTS ratings (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ride_id INTEGER NOT NULL UNIQUE,
    rider_id INTEGER NOT NULL,
    driver_profile_id INTEGER NOT NULL,
    rating_score INTEGER NOT NULL CHECK (rating_score BETWEEN 1 AND 5),
    feedback_text TEXT,
    created_at TEXT NOT NULL DEFAULT (datetime('now')),
    FOREIGN KEY (ride_id) REFERENCES rides(id) ON DELETE CASCADE,
    FOREIGN KEY (rider_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE CASCADE
  );
`);

function seedDatabaseIfEmpty(): void {
  const countRow = db.prepare('SELECT COUNT(*) AS cnt FROM users').get() as { cnt: number };
  if (countRow.cnt > 0) return;

  const defaultPasswordHash = hashSecret('Rideshare2026!');

  const insertUser = db.prepare(
    'INSERT INTO users (full_name, email, phone, password_hash, role, is_email_verified) VALUES (?, ?, ?, ?, ?, 1)',
  );

  const adminId = Number(
    insertUser.run('Platform Admin', 'admin@rideshare.app', '+263 77 100 0001', defaultPasswordHash, 'admin')
      .lastInsertRowid,
  );
  const riderId = Number(
    insertUser.run(
      'Tadiwa Chirinda',
      'tadiwa.rider@rideshare.app',
      '+263 77 234 8910',
      defaultPasswordHash,
      'rider',
    ).lastInsertRowid,
  );
  const michaelUserId = Number(
    insertUser.run(
      'Michael K.',
      'michael.driver@rideshare.app',
      '+263 77 451 9920',
      defaultPasswordHash,
      'driver',
    ).lastInsertRowid,
  );
  const tariroUserId = Number(
    insertUser.run(
      'Tariro M.',
      'tariro.driver@rideshare.app',
      '+263 77 812 3304',
      defaultPasswordHash,
      'driver',
    ).lastInsertRowid,
  );
  const janeUserId = Number(
    insertUser.run(
      'Jane Doe',
      'jane.driver@rideshare.app',
      '+263 71 609 4412',
      defaultPasswordHash,
      'driver',
    ).lastInsertRowid,
  );

  const insertProfile = db.prepare(
    `INSERT INTO driver_profiles
     (user_id, physical_address, emergency_contact_name, emergency_contact_phone, id_type, id_number, license_number, application_status, review_notes, reviewed_at, reviewed_by)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
  );

  const michaelProfileId = Number(
    insertProfile.run(
      michaelUserId,
      '14 Borrowdale Rd, Harare',
      'Grace K.',
      '+263 77 451 9921',
      'national_id',
      '63-204118-K19',
      'DL-ZW-88412',
      'approved',
      'All identity and vehicle inspection documents verified.',
      new Date().toISOString(),
      adminId,
    ).lastInsertRowid,
  );

  const tariroProfileId = Number(
    insertProfile.run(
      tariroUserId,
      '88 Josiah Tongogara Ave, Harare',
      'Farai M.',
      '+263 77 812 3305',
      'national_id',
      '63-188420-M22',
      'DL-ZW-77301',
      'approved',
      'Verified and active.',
      new Date().toISOString(),
      adminId,
    ).lastInsertRowid,
  );

  const janeProfileId = Number(
    insertProfile.run(
      janeUserId,
      '27 Lomagundi Rd, Avondale, Harare',
      'David Doe',
      '+263 71 609 4413',
      'national_id',
      '63-199281-Z45',
      'DL-ZW-91044',
      'pending',
      null,
      null,
      null,
    ).lastInsertRowid,
  );

  const insertVehicle = db.prepare(
    `INSERT INTO vehicles (driver_profile_id, make, model, production_year, color, seating_capacity, license_plate)
     VALUES (?, ?, ?, ?, ?, ?, ?)`,
  );
  insertVehicle.run(michaelProfileId, 'Honda', 'Fit', 2019, 'Silver', 4, 'AFG-8812');
  insertVehicle.run(tariroProfileId, 'Toyota', 'Aqua', 2020, 'Pearl White', 4, 'AFK-3109');
  insertVehicle.run(janeProfileId, 'Toyota', 'Vitz', 2018, 'Midnight Blue', 4, 'AGE-4921');

  const insertDoc = db.prepare(
    'INSERT INTO driver_documents (driver_profile_id, document_type, file_url) VALUES (?, ?, ?)',
  );
  insertDoc.run(michaelProfileId, 'identity_photo', 'sample://national_id_michael.jpg');
  insertDoc.run(michaelProfileId, 'drivers_license_front', 'sample://license_front_michael.jpg');
  insertDoc.run(michaelProfileId, 'vehicle_logbook', 'sample://logbook_afg8812.pdf');
  insertDoc.run(michaelProfileId, 'vehicle_insurance', 'sample://insurance_afg8812.pdf');

  insertDoc.run(janeProfileId, 'identity_photo', 'sample://national_id_jane.jpg');
  insertDoc.run(janeProfileId, 'drivers_license_front', 'sample://license_front_jane.jpg');
  insertDoc.run(janeProfileId, 'vehicle_logbook', 'sample://logbook_age4921.pdf');

  const insertLoc = db.prepare(
    'INSERT INTO saved_locations (user_id, label, address, latitude, longitude) VALUES (?, ?, ?, ?, ?)',
  );
  insertLoc.run(riderId, 'Home', '19 Baines Ave, Avenues, Harare', -17.8195, 31.0456);
  insertLoc.run(riderId, 'Work', 'Samora Machel Ave, CBD, Harare', -17.8292, 31.0522);
  insertLoc.run(riderId, 'Avondale', 'Avondale Shopping Centre, Harare', -17.8012, 31.0365);

  const pastRideId = Number(
    db
      .prepare(
        `INSERT INTO rides (rider_id, driver_profile_id, pickup_address, dropoff_address, proposed_fare, final_agreed_fare, boarding_pin, status, started_at, completed_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, 'completed', datetime('now', '-2 days'), datetime('now', '-2 days', '+20 minutes'))`,
      )
      .run(riderId, michaelProfileId, '19 Baines Ave, Harare', "Borrowdale Sam Levy's Village", 7.5, 7.5, '4192')
      .lastInsertRowid,
  );

  db.prepare(
    'INSERT INTO ratings (ride_id, rider_id, driver_profile_id, rating_score, feedback_text) VALUES (?, ?, ?, 5, ?)',
  ).run(pastRideId, riderId, michaelProfileId, 'Punctual pickup and spotless car.');

  const activeRideId = Number(
    db
      .prepare(
        `INSERT INTO rides (rider_id, pickup_address, dropoff_address, proposed_fare, status)
         VALUES (?, ?, ?, ?, 'searching')`,
      )
      .run(riderId, 'Samora Machel Ave, Harare', 'Avondale Shopping Centre', 5.0)
      .lastInsertRowid,
  );

  const insertBid = db.prepare(
    "INSERT INTO ride_bids (ride_id, driver_profile_id, bid_amount, notes, status) VALUES (?, ?, ?, ?, 'pending')",
  );
  insertBid.run(activeRideId, michaelProfileId, 5.0, '2 mins away, ready to pick up.');
  insertBid.run(activeRideId, tariroProfileId, 6.0, 'AC on, slight traffic on King George Rd.');
}

seedDatabaseIfEmpty();

// ==========================================
// HTTP HELPERS
// ==========================================
function sendJson(res: http.ServerResponse, status: number, body: unknown): void {
  const payload = JSON.stringify(body);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  });
  res.end(payload);
}

async function readJsonBody(req: http.IncomingMessage): Promise<Record<string, unknown>> {
  return new Promise((resolve, reject) => {
    let raw = '';
    let bytes = 0;
    req.on('data', (chunk: Buffer) => {
      bytes += chunk.length;
      if (bytes > 6 * 1024 * 1024) {
        reject(new Error('Request payload too large.'));
        req.destroy();
        return;
      }
      raw += chunk.toString('utf8');
    });
    req.on('end', () => {
      if (!raw.trim()) {
        resolve({});
        return;
      }
      try {
        resolve(JSON.parse(raw) as Record<string, unknown>);
      } catch {
        reject(new Error('Invalid JSON request body.'));
      }
    });
    req.on('error', reject);
  });
}

function getAuthUser(req: http.IncomingMessage): AuthUserPayload | null {
  const header = req.headers.authorization;
  if (!header || !header.startsWith('Bearer ')) return null;
  const token = header.slice(7).trim();
  const payload = verifyJwt(token);
  if (!payload) return null;
  const user = db.prepare('SELECT id, role, email FROM users WHERE id = ?').get(payload.id) as
    | { id: number; role: UserRole; email: string }
    | undefined;
  return user ?? null;
}

function dispatchVerificationEmail(userId: number, email: string, name: string): void {
  const code = generateSixDigitOtp();
  const codeHash = hashSecret(code);
  const expiresAt = Date.now() + 15 * 60 * 1000;
  db.prepare(
    'INSERT INTO email_verifications (user_id, email, code_hash, expires_at) VALUES (?, ?, ?, ?)',
  ).run(userId, email, codeHash, expiresAt);

  emailInbox.unshift({
    id: Date.now() + Math.floor(Math.random() * 1000),
    recipient: email,
    subject: 'Verify your Rideshare account',
    code,
    body_preview: `Hi ${name}, welcome to Rideshare. Your 6-digit verification code is ${code} (expires in 15 mins).`,
    sent_at: new Date().toISOString(),
    is_read: false,
  });
  if (emailInbox.length > 20) emailInbox.length = 20;
}

function getDriverApplicationByProfileId(profileId: number) {
  const appRow = db
    .prepare(
      `SELECT dp.*, u.full_name, u.email, u.phone,
              v.make, v.model, v.production_year, v.color, v.seating_capacity, v.license_plate
       FROM driver_profiles dp
       JOIN users u ON dp.user_id = u.id
       LEFT JOIN vehicles v ON v.driver_profile_id = dp.id
       WHERE dp.id = ?`,
    )
    .get(profileId) as Record<string, unknown> | undefined;
  if (!appRow) return null;

  const docs = db
    .prepare('SELECT id, document_type, file_url, uploaded_at FROM driver_documents WHERE driver_profile_id = ?')
    .all(profileId);
  const ratingStats = db
    .prepare('SELECT AVG(rating_score) AS avg_rating, COUNT(*) AS cnt FROM ratings WHERE driver_profile_id = ?')
    .get(profileId) as { avg_rating: number | null; cnt: number };
  const completedStats = db
    .prepare("SELECT COUNT(*) AS cnt FROM rides WHERE driver_profile_id = ? AND status = 'completed'")
    .get(profileId) as { cnt: number };

  return {
    ...appRow,
    documents: docs,
    average_rating: ratingStats.avg_rating !== null ? Number(ratingStats.avg_rating.toFixed(1)) : 5.0,
    completed_trips: completedStats.cnt,
  };
}

function getAllDriverApplications(statusFilter?: string) {
  const rows = statusFilter
    ? (db.prepare('SELECT id FROM driver_profiles WHERE application_status = ? ORDER BY submitted_at DESC').all(
        statusFilter,
      ) as Array<{ id: number }>)
    : (db.prepare('SELECT id FROM driver_profiles ORDER BY submitted_at DESC').all() as Array<{ id: number }>);
  return rows.map((r) => getDriverApplicationByProfileId(r.id)).filter(Boolean);
}

function enrichRide(rideRow: Record<string, unknown>) {
  const rideId = Number(rideRow.id);
  const rider = db
    .prepare('SELECT id, full_name, email, phone FROM users WHERE id = ?')
    .get(Number(rideRow.rider_id));
  const driverApp =
    rideRow.driver_profile_id != null
      ? getDriverApplicationByProfileId(Number(rideRow.driver_profile_id))
      : null;

  const bidRows = db
    .prepare('SELECT * FROM ride_bids WHERE ride_id = ? ORDER BY created_at DESC')
    .all(rideId) as Array<Record<string, unknown>>;
  const bids = bidRows.map((b) => ({
    ...b,
    driver: getDriverApplicationByProfileId(Number(b.driver_profile_id)),
  }));

  const rating = db.prepare('SELECT * FROM ratings WHERE ride_id = ?').get(rideId) ?? null;

  return {
    ...rideRow,
    rider,
    driver: driverApp,
    bids,
    rating,
  };
}

function getWorkspaceSnapshot(user: AuthUserPayload | null) {
  const users = db
    .prepare('SELECT id, full_name, email, phone, role, is_email_verified, created_at FROM users ORDER BY id ASC')
    .all();

  const currentUser = user
    ? db
        .prepare('SELECT id, full_name, email, phone, role, is_email_verified, created_at FROM users WHERE id = ?')
        .get(user.id) ?? null
    : null;

  const savedLocations = user
    ? db.prepare('SELECT * FROM saved_locations WHERE user_id = ? ORDER BY id DESC').all(user.id)
    : [];

  const driverProfileRow = user
    ? (db.prepare('SELECT id FROM driver_profiles WHERE user_id = ?').get(user.id) as { id: number } | undefined)
    : undefined;
  const driverApplication = driverProfileRow ? getDriverApplicationByProfileId(driverProfileRow.id) : null;

  const allRideRows = db.prepare('SELECT * FROM rides ORDER BY id DESC').all() as Array<Record<string, unknown>>;
  const enrichedRides = allRideRows.map(enrichRide);

  const riderRides = user ? enrichedRides.filter((r) => Number(r.rider_id) === user.id) : [];
  const searchingRides = enrichedRides.filter((r) => r.status === 'searching');
  const driverAssignedRides = driverProfileRow
    ? enrichedRides.filter((r) => Number(r.driver_profile_id) === driverProfileRow.id)
    : [];

  return {
    currentUser,
    users,
    emailInbox,
    savedLocations,
    driverApplication,
    riderRides,
    searchingRides,
    driverAssignedRides,
    allApplications: user?.role === 'admin' ? getAllDriverApplications() : [],
    allPlatformRides: user?.role === 'admin' ? enrichedRides : [],
  };
}

// ==========================================
// SERVER & ROUTES
// ==========================================
const server = http.createServer(async (req, res) => {
  try {
    const reqUrl = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
    const pathname = reqUrl.pathname;
    const method = req.method || 'GET';

    // Serve frontend HTML & assets
    if (method === 'GET' && pathname === '/') {
      const html = fs.readFileSync(path.join(ROOT_DIR, 'index.html'), 'utf8');
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-cache' });
      res.end(html);
      return;
    }

    if (method === 'GET' && pathname === '/app.js') {
      const js = fs.readFileSync(path.join(ROOT_DIR, 'public/app.js'), 'utf8');
      res.writeHead(200, { 'Content-Type': 'application/javascript; charset=utf-8', 'Cache-Control': 'no-cache' });
      res.end(js);
      return;
    }

    if (method === 'GET' && pathname === '/api/health') {
      sendJson(res, 200, { status: 'ok' });
      return;
    }

    if (method === 'GET' && pathname === '/api/export/modules') {
      sendJson(res, 200, { modules: getExportModulesManifest() });
      return;
    }

    if (method === 'GET' && pathname === '/api/export/download') {
      const moduleKey = reqUrl.searchParams.get('module') || 'all';
      return handleExportDownload(res, moduleKey);
    }

    // Bootstrap / Workspace State
    if (method === 'GET' && pathname === '/api/workspace') {
      const authUser = getAuthUser(req);
      sendJson(res, 200, getWorkspaceSnapshot(authUser));
      return;
    }

    // ==========================================
    // 1. AUTH & EMAIL OTP VERIFICATION
    // ==========================================
    if (method === 'POST' && pathname === '/api/auth/register') {
      const body = await readJsonBody(req);
      const fullName = String(body.full_name || '').trim();
      const email = String(body.email || '').trim().toLowerCase();
      const phone = String(body.phone || '').trim();
      const password = String(body.password || '');
      const role = body.role === 'driver' ? 'driver' : 'rider';

      if (fullName.length < 2 || !email.includes('@') || phone.length < 7 || password.length < 6) {
        sendJson(res, 400, {
          error: 'Provide full name, valid email, phone number, and password (min 6 characters).',
        });
        return;
      }

      const existing = db.prepare('SELECT id FROM users WHERE email = ?').get(email);
      if (existing) {
        sendJson(res, 409, { error: 'An account with this email already exists.' });
        return;
      }

      const passwordHash = hashSecret(password);
      const userId = Number(
        db
          .prepare(
            'INSERT INTO users (full_name, email, phone, password_hash, role, is_email_verified) VALUES (?, ?, ?, ?, ?, 0)',
          )
          .run(fullName, email, phone, passwordHash, role).lastInsertRowid,
      );

      dispatchVerificationEmail(userId, email, fullName);
      sendJson(res, 201, {
        message: 'Registered! Check the Verification Inbox for your 6-digit code.',
        userId,
        email,
      });
      return;
    }

    if (method === 'POST' && pathname === '/api/auth/resend-otp') {
      const body = await readJsonBody(req);
      const email = String(body.email || '').trim().toLowerCase();
      const user = db.prepare('SELECT id, full_name, is_email_verified FROM users WHERE email = ?').get(email) as
        | { id: number; full_name: string; is_email_verified: number }
        | undefined;
      if (!user) {
        sendJson(res, 404, { error: `No account found for ${email}.` });
        return;
      }
      if (user.is_email_verified === 1) {
        sendJson(res, 400, { error: 'Email is already verified. You can sign in.' });
        return;
      }
      dispatchVerificationEmail(user.id, email, user.full_name);
      sendJson(res, 200, { message: `New 6-digit verification code sent to ${email}.` });
      return;
    }

    if (method === 'POST' && pathname === '/api/auth/verify-email') {
      const body = await readJsonBody(req);
      const email = String(body.email || '').trim().toLowerCase();
      const code = String(body.code || '').trim();
      if (!/^\d{6}$/.test(code)) {
        sendJson(res, 400, { error: 'Enter a valid 6-digit numeric code.' });
        return;
      }

      const record = db
        .prepare(
          'SELECT * FROM email_verifications WHERE email = ? AND is_used = 0 AND expires_at > ? ORDER BY id DESC LIMIT 1',
        )
        .get(email, Date.now()) as { id: number; user_id: number; code_hash: string } | undefined;

      if (!record || !verifySecret(code, record.code_hash)) {
        sendJson(res, 400, { error: 'Invalid or expired verification code.' });
        return;
      }

      db.prepare('UPDATE email_verifications SET is_used = 1 WHERE id = ?').run(record.id);
      db.prepare('UPDATE users SET is_email_verified = 1 WHERE id = ?').run(record.user_id);

      const user = db
        .prepare('SELECT id, full_name, email, phone, role FROM users WHERE id = ?')
        .get(record.user_id) as { id: number; full_name: string; email: string; phone: string; role: UserRole };
      const token = signJwt({ id: user.id, role: user.role, email: user.email });
      sendJson(res, 200, { message: 'Email verified successfully!', token, user });
      return;
    }

    if (method === 'POST' && pathname === '/api/auth/login') {
      const body = await readJsonBody(req);
      const email = String(body.email || '').trim().toLowerCase();
      const password = String(body.password || '');
      const user = db.prepare('SELECT * FROM users WHERE email = ?').get(email) as
        | {
            id: number;
            full_name: string;
            email: string;
            phone: string;
            password_hash: string;
            role: UserRole;
            is_email_verified: number;
          }
        | undefined;

      if (!user || !verifySecret(password, user.password_hash)) {
        sendJson(res, 401, { error: 'Invalid email or password.' });
        return;
      }
      if (user.is_email_verified !== 1) {
        sendJson(res, 403, { error: 'Please verify your email address with your 6-digit OTP first.' });
        return;
      }

      const token = signJwt({ id: user.id, role: user.role, email: user.email });
      sendJson(res, 200, {
        token,
        user: { id: user.id, full_name: user.full_name, email: user.email, phone: user.phone, role: user.role },
      });
      return;
    }

    if (method === 'POST' && pathname === '/api/auth/quick-switch') {
      const body = await readJsonBody(req);
      const userId = Number(body.user_id);
      const user = db
        .prepare('SELECT id, full_name, email, phone, role, is_email_verified FROM users WHERE id = ?')
        .get(userId) as
        | {
            id: number;
            full_name: string;
            email: string;
            phone: string;
            role: UserRole;
            is_email_verified: number;
          }
        | undefined;
      if (!user || user.is_email_verified !== 1) {
        sendJson(res, 404, { error: 'Verified account not found.' });
        return;
      }
      const token = signJwt({ id: user.id, role: user.role, email: user.email });
      sendJson(res, 200, { token, user });
      return;
    }

    if (method === 'POST' && pathname === '/api/auth/inbox/read') {
      for (const msg of emailInbox) msg.is_read = true;
      sendJson(res, 200, { ok: true });
      return;
    }

    // ==========================================
    // 2. DRIVER ONBOARDING
    // ==========================================
    if (method === 'POST' && pathname === '/api/driver/onboard') {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      if (authUser.role !== 'driver') {
        return sendJson(res, 403, { error: 'Switch to a Driver account to submit onboarding.' });
      }

      const body = await readJsonBody(req);
      const physicalAddress = String(body.physical_address || '').trim();
      const ecName = String(body.emergency_contact_name || '').trim();
      const ecPhone = String(body.emergency_contact_phone || '').trim();
      const idType = body.id_type === 'passport' ? 'passport' : 'national_id';
      const idNumber = String(body.id_number || '').trim();
      const licenseNumber = String(body.license_number || '').trim();
      const make = String(body.make || '').trim();
      const model = String(body.model || '').trim();
      const productionYear = Number(body.production_year);
      const color = String(body.color || '').trim();
      const seatingCapacity = Number(body.seating_capacity);
      const licensePlate = String(body.license_plate || '').trim().toUpperCase();
      const documents = Array.isArray(body.documents)
        ? (body.documents as Array<{ document_type?: string; file_url?: string }>)
        : [];

      if (!physicalAddress || !ecName || !ecPhone || !idNumber || !licenseNumber) {
        return sendJson(res, 400, { error: 'Complete all identity and emergency contact fields.' });
      }
      if (!make || !model || !color || !licensePlate || !Number.isInteger(productionYear) || productionYear < 1995) {
        return sendJson(res, 400, { error: 'Complete all vehicle fields with a valid production year.' });
      }
      if (!Number.isInteger(seatingCapacity) || seatingCapacity < 1 || seatingCapacity > 14) {
        return sendJson(res, 400, { error: 'Seating capacity must be between 1 and 14.' });
      }
      if (documents.length === 0) {
        return sendJson(res, 400, { error: 'Attach at least one verification document.' });
      }

      const existing = db
        .prepare('SELECT id FROM driver_profiles WHERE user_id = ?')
        .get(authUser.id) as { id: number } | undefined;

      let driverProfileId: number;
      db.exec('BEGIN');
      try {
        if (existing) {
          driverProfileId = existing.id;
          db.prepare(
            `UPDATE driver_profiles
             SET physical_address = ?, emergency_contact_name = ?, emergency_contact_phone = ?,
                 id_type = ?, id_number = ?, license_number = ?, application_status = 'pending',
                 review_notes = NULL, reviewed_at = NULL, reviewed_by = NULL, submitted_at = datetime('now')
             WHERE id = ?`,
          ).run(physicalAddress, ecName, ecPhone, idType, idNumber, licenseNumber, driverProfileId);
          db.prepare('DELETE FROM vehicles WHERE driver_profile_id = ?').run(driverProfileId);
          db.prepare('DELETE FROM driver_documents WHERE driver_profile_id = ?').run(driverProfileId);
        } else {
          driverProfileId = Number(
            db
              .prepare(
                `INSERT INTO driver_profiles
                 (user_id, physical_address, emergency_contact_name, emergency_contact_phone, id_type, id_number, license_number, application_status)
                 VALUES (?, ?, ?, ?, ?, ?, ?, 'pending')`,
              )
              .run(authUser.id, physicalAddress, ecName, ecPhone, idType, idNumber, licenseNumber)
              .lastInsertRowid,
          );
        }

        db.prepare(
          `INSERT INTO vehicles (driver_profile_id, make, model, production_year, color, seating_capacity, license_plate)
           VALUES (?, ?, ?, ?, ?, ?, ?)`,
        ).run(driverProfileId, make, model, productionYear, color, seatingCapacity, licensePlate);

        const validDocTypes = new Set([
          'identity_photo',
          'drivers_license_front',
          'drivers_license_back',
          'vehicle_logbook',
          'vehicle_insurance',
          'driver_photo',
          'vehicle_photo',
        ]);
        const insDoc = db.prepare(
          'INSERT INTO driver_documents (driver_profile_id, document_type, file_url) VALUES (?, ?, ?)',
        );
        for (const doc of documents) {
          const dt = String(doc.document_type || '');
          const url = String(doc.file_url || '');
          if (validDocTypes.has(dt) && url) {
            insDoc.run(driverProfileId, dt, url.slice(0, 500));
          }
        }
        db.exec('COMMIT');
      } catch (err) {
        db.exec('ROLLBACK');
        const msg = err instanceof Error && err.message.includes('UNIQUE')
          ? 'License plate is already registered.'
          : 'Driver onboarding failed.';
        return sendJson(res, 400, { error: msg });
      }

      sendJson(res, 201, {
        message: 'Driver application submitted and currently under Admin review.',
        status: 'pending',
      });
      return;
    }

    // ==========================================
    // 3. ADMIN APPLICATION REVIEW
    // ==========================================
    if (method === 'GET' && pathname === '/api/admin/applications') {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      if (authUser.role !== 'admin') return sendJson(res, 403, { error: 'Admin access required.' });
      const status = reqUrl.searchParams.get('status') || undefined;
      sendJson(res, 200, { applications: getAllDriverApplications(status) });
      return;
    }

    const reviewMatch = pathname.match(/^\/api\/admin\/applications\/(\d+)\/review$/);
    if (method === 'PATCH' && reviewMatch) {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      if (authUser.role !== 'admin') return sendJson(res, 403, { error: 'Admin access required.' });

      const profileId = Number(reviewMatch[1]);
      const body = await readJsonBody(req);
      const newStatus = body.action === 'approve' ? 'approved' : 'rejected';
      const notes = typeof body.review_notes === 'string' && body.review_notes.trim()
        ? body.review_notes.trim()
        : null;

      db.prepare(
        `UPDATE driver_profiles
         SET application_status = ?, review_notes = ?, reviewed_at = datetime('now'), reviewed_by = ?
         WHERE id = ?`,
      ).run(newStatus, notes, authUser.id, profileId);

      sendJson(res, 200, { message: `Application ${newStatus} successfully.` });
      return;
    }

    // ==========================================
    // 4. RIDER SAVED PLACES, BIDDING, PIN & RATINGS
    // ==========================================
    if (method === 'POST' && pathname === '/api/saved-locations') {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      const body = await readJsonBody(req);
      const label = String(body.label || '').trim();
      const address = String(body.address || '').trim();
      if (!label || !address) return sendJson(res, 400, { error: 'Label and address are required.' });
      db.prepare('INSERT INTO saved_locations (user_id, label, address) VALUES (?, ?, ?)').run(
        authUser.id,
        label,
        address,
      );
      sendJson(res, 201, { message: `Saved '${label}'.` });
      return;
    }

    const deleteLocMatch = pathname.match(/^\/api\/saved-locations\/(\d+)$/);
    if (method === 'DELETE' && deleteLocMatch) {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      db.prepare('DELETE FROM saved_locations WHERE id = ? AND user_id = ?').run(
        Number(deleteLocMatch[1]),
        authUser.id,
      );
      sendJson(res, 200, { ok: true });
      return;
    }

    if (method === 'POST' && pathname === '/api/rides/propose') {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      if (authUser.role !== 'rider') return sendJson(res, 403, { error: 'Rider account required.' });

      const body = await readJsonBody(req);
      const pickup = String(body.pickup_address || '').trim();
      const dropoff = String(body.dropoff_address || '').trim();
      const fare = Number(body.proposed_fare);
      if (!pickup || !dropoff || !Number.isFinite(fare) || fare <= 0) {
        return sendJson(res, 400, { error: 'Provide pickup, destination, and a fare greater than $0.' });
      }

      const rideId = Number(
        db
          .prepare(
            "INSERT INTO rides (rider_id, pickup_address, dropoff_address, proposed_fare, status) VALUES (?, ?, ?, ?, 'searching')",
          )
          .run(authUser.id, pickup, dropoff, fare).lastInsertRowid,
      );
      sendJson(res, 201, { ride_id: rideId, status: 'searching', proposed_fare: fare });
      return;
    }

    const cancelRideMatch = pathname.match(/^\/api\/rides\/(\d+)\/cancel$/);
    if (method === 'POST' && cancelRideMatch) {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      db.prepare("UPDATE rides SET status = 'cancelled' WHERE id = ? AND rider_id = ? AND status = 'searching'").run(
        Number(cancelRideMatch[1]),
        authUser.id,
      );
      sendJson(res, 200, { message: 'Ride proposal cancelled.' });
      return;
    }

    const bidRideMatch = pathname.match(/^\/api\/rides\/(\d+)\/bids$/);
    if (method === 'POST' && bidRideMatch) {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      if (authUser.role !== 'driver') return sendJson(res, 403, { error: 'Driver account required.' });

      const profile = db
        .prepare('SELECT id, application_status FROM driver_profiles WHERE user_id = ?')
        .get(authUser.id) as { id: number; application_status: string } | undefined;
      if (!profile || profile.application_status !== 'approved') {
        return sendJson(res, 403, { error: 'Only approved drivers can bid on rides.' });
      }

      const rideId = Number(bidRideMatch[1]);
      const ride = db.prepare('SELECT id, status FROM rides WHERE id = ?').get(rideId) as
        | { id: number; status: string }
        | undefined;
      if (!ride || ride.status !== 'searching') {
        return sendJson(res, 400, { error: 'Ride is not open for bidding.' });
      }

      const body = await readJsonBody(req);
      const amount = Number(body.bid_amount);
      const notes = typeof body.notes === 'string' && body.notes.trim() ? body.notes.trim() : null;
      if (!Number.isFinite(amount) || amount <= 0) {
        return sendJson(res, 400, { error: 'Bid amount must be greater than $0.' });
      }

      db.prepare('INSERT INTO ride_bids (ride_id, driver_profile_id, bid_amount, notes) VALUES (?, ?, ?, ?)').run(
        rideId,
        profile.id,
        amount,
        notes,
      );
      sendJson(res, 201, { message: 'Offer submitted to rider!' });
      return;
    }

    const acceptBidMatch = pathname.match(/^\/api\/rides\/(\d+)\/accept-bid$/);
    if (method === 'POST' && acceptBidMatch) {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      if (authUser.role !== 'rider') return sendJson(res, 403, { error: 'Rider account required.' });

      const rideId = Number(acceptBidMatch[1]);
      const body = await readJsonBody(req);
      const bidId = Number(body.bid_id);

      const ride = db.prepare('SELECT * FROM rides WHERE id = ?').get(rideId) as
        | { id: number; rider_id: number; status: string }
        | undefined;
      if (!ride || ride.rider_id !== authUser.id || ride.status !== 'searching') {
        return sendJson(res, 400, { error: 'Ride cannot accept bids right now.' });
      }

      const bid = db
        .prepare('SELECT * FROM ride_bids WHERE id = ? AND ride_id = ?')
        .get(bidId, rideId) as { id: number; driver_profile_id: number; bid_amount: number } | undefined;
      if (!bid) return sendJson(res, 404, { error: 'Bid not found.' });

      const boardingPin = generateFourDigitPin();
      db.exec('BEGIN');
      try {
        db.prepare(
          "UPDATE rides SET driver_profile_id = ?, final_agreed_fare = ?, boarding_pin = ?, status = 'accepted' WHERE id = ?",
        ).run(bid.driver_profile_id, bid.bid_amount, boardingPin, rideId);
        db.prepare("UPDATE ride_bids SET status = 'accepted' WHERE id = ?").run(bidId);
        db.prepare("UPDATE ride_bids SET status = 'rejected' WHERE ride_id = ? AND id != ?").run(rideId, bidId);
        db.exec('COMMIT');
      } catch (err) {
        db.exec('ROLLBACK');
        throw err;
      }

      sendJson(res, 200, {
        message: 'Driver assigned!',
        boarding_pin: boardingPin,
        agreed_fare: bid.bid_amount,
      });
      return;
    }

    const verifyPinMatch = pathname.match(/^\/api\/rides\/(\d+)\/verify-boarding-pin$/);
    if (method === 'POST' && verifyPinMatch) {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      if (authUser.role !== 'driver') return sendJson(res, 403, { error: 'Driver account required.' });

      const profile = db
        .prepare('SELECT id FROM driver_profiles WHERE user_id = ?')
        .get(authUser.id) as { id: number } | undefined;
      const rideId = Number(verifyPinMatch[1]);
      const ride = db.prepare('SELECT * FROM rides WHERE id = ?').get(rideId) as
        | { id: number; driver_profile_id: number | null; boarding_pin: string | null; status: string }
        | undefined;

      if (!profile || !ride || ride.driver_profile_id !== profile.id) {
        return sendJson(res, 403, { error: 'You are not the assigned driver for this trip.' });
      }
      if (ride.status !== 'accepted') {
        return sendJson(res, 400, { error: 'Trip is not awaiting boarding PIN.' });
      }

      const body = await readJsonBody(req);
      const pin = String(body.pin || '').trim();
      if (!pin || ride.boarding_pin !== pin) {
        return sendJson(res, 400, { error: 'Invalid 4-digit boarding PIN.' });
      }

      db.prepare("UPDATE rides SET status = 'in_transit', started_at = datetime('now') WHERE id = ?").run(rideId);
      sendJson(res, 200, { message: 'Boarding PIN verified. Trip is now In Transit!', status: 'in_transit' });
      return;
    }

    const completeMatch = pathname.match(/^\/api\/rides\/(\d+)\/complete$/);
    if (method === 'POST' && completeMatch) {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      if (authUser.role !== 'driver') return sendJson(res, 403, { error: 'Driver account required.' });

      const profile = db
        .prepare('SELECT id FROM driver_profiles WHERE user_id = ?')
        .get(authUser.id) as { id: number } | undefined;
      const rideId = Number(completeMatch[1]);
      const ride = db.prepare('SELECT * FROM rides WHERE id = ?').get(rideId) as
        | { id: number; driver_profile_id: number | null; status: string }
        | undefined;

      if (!profile || !ride || ride.driver_profile_id !== profile.id) {
        return sendJson(res, 403, { error: 'You are not the assigned driver for this trip.' });
      }
      if (ride.status !== 'in_transit') {
        return sendJson(res, 400, { error: 'Trip must be in transit before completion.' });
      }

      db.prepare("UPDATE rides SET status = 'completed', completed_at = datetime('now') WHERE id = ?").run(rideId);
      sendJson(res, 200, { message: 'Trip marked completed. Ready for rider rating!', status: 'completed' });
      return;
    }

    const rateMatch = pathname.match(/^\/api\/rides\/(\d+)\/rate$/);
    if (method === 'POST' && rateMatch) {
      const authUser = getAuthUser(req);
      if (!authUser) return sendJson(res, 401, { error: 'Sign in required.' });
      if (authUser.role !== 'rider') return sendJson(res, 403, { error: 'Rider account required.' });

      const rideId = Number(rateMatch[1]);
      const ride = db.prepare('SELECT * FROM rides WHERE id = ?').get(rideId) as
        | { id: number; rider_id: number; driver_profile_id: number | null; status: string }
        | undefined;
      if (!ride || ride.rider_id !== authUser.id) {
        return sendJson(res, 403, { error: 'Only the rider who booked this trip can rate it.' });
      }
      if (ride.status !== 'completed' || !ride.driver_profile_id) {
        return sendJson(res, 400, { error: 'Ratings can only be submitted after trip completion.' });
      }

      const body = await readJsonBody(req);
      const score = Number(body.rating_score);
      const feedback = typeof body.feedback_text === 'string' && body.feedback_text.trim()
        ? body.feedback_text.trim()
        : null;
      if (!Number.isInteger(score) || score < 1 || score > 5) {
        return sendJson(res, 400, { error: 'Select a rating between 1 and 5 stars.' });
      }

      db.prepare(
        'INSERT OR REPLACE INTO ratings (ride_id, rider_id, driver_profile_id, rating_score, feedback_text) VALUES (?, ?, ?, ?, ?)',
      ).run(rideId, authUser.id, ride.driver_profile_id, score, feedback);

      sendJson(res, 201, { message: 'Thank you for rating your driver!' });
      return;
    }

    sendJson(res, 404, { error: 'Endpoint not found.' });
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Unexpected server error.';
    sendJson(res, 500, { error: message });
  }
});

// ==========================================
// 5. MODULAR PROJECT EXPORT (ZIP / SQL / APK)
// ==========================================
interface ExportEntry {
  srcPath: string;
  archivePath: string;
}

function walkFilesRecursive(dirAbs: string, baseRel: string): Array<{ abs: string; rel: string }> {
  const results: Array<{ abs: string; rel: string }> = [];
  if (!fs.existsSync(dirAbs)) return results;
  for (const entry of fs.readdirSync(dirAbs, { withFileTypes: true })) {
    if (entry.isSymbolicLink()) continue;
    const childAbs = path.join(dirAbs, entry.name);
    const childRel = path.posix.join(baseRel, entry.name);
    if (entry.isDirectory()) {
      results.push(...walkFilesRecursive(childAbs, childRel));
    } else if (entry.isFile()) {
      results.push({ abs: childAbs, rel: childRel });
    }
  }
  return results;
}

function collectModuleEntries(moduleKey: string): ExportEntry[] {
  const dbEntries: ExportEntry[] = [
    { srcPath: path.join(ROOT_DIR, 'schema.sql'), archivePath: '01-database-schema/schema.sql' },
  ].filter((e) => fs.existsSync(e.srcPath));

  const backendEntries: ExportEntry[] = [
    { srcPath: path.join(ROOT_DIR, 'server.ts'), archivePath: '02-backend-api/server.ts' },
    { srcPath: path.join(ROOT_DIR, 'package.json'), archivePath: '02-backend-api/package.json' },
    { srcPath: path.join(ROOT_DIR, '.env.example'), archivePath: '02-backend-api/.env.example' },
  ].filter((e) => fs.existsSync(e.srcPath));

  const frontendEntries: ExportEntry[] = [
    { srcPath: path.join(ROOT_DIR, 'index.html'), archivePath: '03-web-frontend/index.html' },
    { srcPath: path.join(ROOT_DIR, 'public/app.js'), archivePath: '03-web-frontend/public/app.js' },
  ].filter((e) => fs.existsSync(e.srcPath));

  const androidRootFiles = [
    'build.gradle.kts',
    'settings.gradle.kts',
    'gradle.properties',
    'gradle/libs.versions.toml',
    'app/build.gradle.kts',
  ];
  const androidEntries: ExportEntry[] = [
    ...androidRootFiles
      .map((rel) => ({ srcPath: path.join(ROOT_DIR, rel), archivePath: `04-android-app/${rel}` }))
      .filter((e) => fs.existsSync(e.srcPath)),
    ...walkFilesRecursive(path.join(ROOT_DIR, 'app/src'), 'app/src').map((f) => ({
      srcPath: f.abs,
      archivePath: `04-android-app/${f.rel}`,
    })),
  ];

  const configEntries: ExportEntry[] = [
    { srcPath: path.join(ROOT_DIR, 'metadata.json'), archivePath: '05-project-config/metadata.json' },
    { srcPath: path.join(ROOT_DIR, '.gitignore'), archivePath: '05-project-config/.gitignore' },
  ].filter((e) => fs.existsSync(e.srcPath));

  switch (moduleKey) {
    case 'database':
      return dbEntries;
    case 'backend':
      return backendEntries.map((e) => ({
        ...e,
        archivePath: e.archivePath.replace(/^02-backend-api\//, ''),
      }));
    case 'frontend':
      return frontendEntries.map((e) => ({
        ...e,
        archivePath: e.archivePath.replace(/^03-web-frontend\//, ''),
      }));
    case 'android':
      return androidEntries.map((e) => ({
        ...e,
        archivePath: e.archivePath.replace(/^04-android-app\//, ''),
      }));
    case 'all':
    default:
      return [...dbEntries, ...backendEntries, ...frontendEntries, ...androidEntries, ...configEntries];
  }
}

function getExportModulesManifest() {
  const allEntries = collectModuleEntries('all');
  const dbEntries = collectModuleEntries('database');
  const backendEntries = collectModuleEntries('backend');
  const frontendEntries = collectModuleEntries('frontend');
  const androidEntries = collectModuleEntries('android');
  const apkPath = path.join(ROOT_DIR, 'app/build/outputs/apk/debug/app-debug.apk');
  const hasApk = fs.existsSync(apkPath);

  return [
    {
      id: 'all',
      title: 'Complete Rideshare Project (All Modules)',
      description: 'Database SQL, Backend API, Web Frontend, Android Kotlin/Compose App & Configs',
      format_badge: '.zip',
      filename: 'rideshare-full-project.zip',
      file_count: allEntries.length,
      sample_files: ['01-database-schema/schema.sql', '02-backend-api/server.ts', '03-web-frontend/index.html', '04-android-app/...'],
    },
    {
      id: 'database',
      title: 'Database Schema Module',
      description: '9-table relational SQL DDL (users, OTPs, drivers, vehicles, rides, bids, ratings)',
      format_badge: '.sql',
      filename: 'rideshare-database-schema.sql',
      file_count: dbEntries.length,
      sample_files: ['schema.sql'],
    },
    {
      id: 'backend',
      title: 'Backend API Module',
      description: 'Node 22 TypeScript REST API, scrypt/JWT auth, SQLite repository & manifest',
      format_badge: '.ts / .json',
      filename: 'rideshare-backend-api.zip',
      file_count: backendEntries.length,
      sample_files: ['server.ts', 'package.json', '.env.example'],
    },
    {
      id: 'frontend',
      title: 'Web Frontend Module',
      description: 'Responsive HTML5/CSS3 shell and vanilla ES module client',
      format_badge: '.html / .js',
      filename: 'rideshare-web-frontend.zip',
      file_count: frontendEntries.length,
      sample_files: ['index.html', 'public/app.js'],
    },
    {
      id: 'android',
      title: 'Android Native App Module',
      description: 'Kotlin + Jetpack Compose UI, Room SQLite DAO/Entities, Gradle & Unit Tests',
      format_badge: '.kt / .xml / .kts',
      filename: 'rideshare-android-app.zip',
      file_count: androidEntries.length,
      sample_files: ['MainActivity.kt', 'RideshareRepository.kt', 'build.gradle.kts'],
    },
    ...(hasApk
      ? [
          {
            id: 'apk',
            title: 'Compiled Android Debug Package',
            description: 'Ready-to-install Android APK compiled from the Kotlin/Compose module',
            format_badge: '.apk',
            filename: 'rideshare-app-debug.apk',
            file_count: 1,
            sample_files: ['app-debug.apk'],
          },
        ]
      : []),
  ];
}

function buildZipBuffer(entries: ExportEntry[], moduleKey: string): Buffer {
  const tmpZip = `/tmp/rideshare-export-${moduleKey}-${Date.now()}.zip`;
  const pyScript = `
import json, sys, zipfile
entries = json.loads(sys.argv[1])
out_path = sys.argv[2]
with zipfile.ZipFile(out_path, 'w', compression=zipfile.ZIP_DEFLATED) as zf:
    for item in entries:
        zf.write(item['srcPath'], item['archivePath'])
`;
  execFileSync('python3', ['-c', pyScript, JSON.stringify(entries), tmpZip]);
  const buf = fs.readFileSync(tmpZip);
  fs.unlinkSync(tmpZip);
  return buf;
}

function handleExportDownload(res: http.ServerResponse, moduleKey: string): void {
  const allowed = new Set(['all', 'database', 'backend', 'frontend', 'android', 'apk']);
  if (!allowed.has(moduleKey)) {
    sendJson(res, 400, { error: 'Unknown export module.' });
    return;
  }

  if (moduleKey === 'database') {
    const sqlPath = path.join(ROOT_DIR, 'schema.sql');
    if (!fs.existsSync(sqlPath)) return sendJson(res, 404, { error: 'schema.sql not found.' });
    const data = fs.readFileSync(sqlPath);
    res.writeHead(200, {
      'Content-Type': 'application/sql; charset=utf-8',
      'Content-Disposition': 'attachment; filename="rideshare-database-schema.sql"',
      'Content-Length': data.length,
      'Cache-Control': 'no-store',
    });
    res.end(data);
    return;
  }

  if (moduleKey === 'apk') {
    const apkPath = path.join(ROOT_DIR, 'app/build/outputs/apk/debug/app-debug.apk');
    if (!fs.existsSync(apkPath)) return sendJson(res, 404, { error: 'Debug APK not built yet.' });
    const stat = fs.statSync(apkPath);
    res.writeHead(200, {
      'Content-Type': 'application/vnd.android.package-archive',
      'Content-Disposition': 'attachment; filename="rideshare-app-debug.apk"',
      'Content-Length': stat.size,
      'Cache-Control': 'no-store',
    });
    fs.createReadStream(apkPath).pipe(res);
    return;
  }

  const filenameMap: Record<string, string> = {
    all: 'rideshare-full-project.zip',
    backend: 'rideshare-backend-api.zip',
    frontend: 'rideshare-web-frontend.zip',
    android: 'rideshare-android-app.zip',
  };
  const entries = collectModuleEntries(moduleKey);
  const zipBuf = buildZipBuffer(entries, moduleKey);
  res.writeHead(200, {
    'Content-Type': 'application/zip',
    'Content-Disposition': `attachment; filename="${filenameMap[moduleKey]}"`,
    'Content-Length': zipBuf.length,
    'Cache-Control': 'no-store',
  });
  res.end(zipBuf);
}

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Rideshare server listening on http://0.0.0.0:${PORT}`);
});
