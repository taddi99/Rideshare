-- Rideshare Platform Database Schema (SQL)
-- 9-Table Relational Schema: Users, Email OTPs, Driver Profiles, Vehicles,
-- Driver Documents, Saved Locations, Rides, Ride Bids, and Trip Ratings.

-- 1. Base Users Table
CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    phone VARCHAR(30) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(16) NOT NULL DEFAULT 'rider' CHECK (role IN ('rider', 'driver', 'admin')),
    is_email_verified BOOLEAN NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 2. Email Verification OTP Tracking
CREATE TABLE IF NOT EXISTS email_verifications (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    email VARCHAR(255) NOT NULL,
    code_hash VARCHAR(255) NOT NULL,
    expires_at BIGINT NOT NULL,
    is_used BOOLEAN NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 3. Driver Profile & Onboarding Verification
CREATE TABLE IF NOT EXISTS driver_profiles (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL UNIQUE,
    physical_address VARCHAR(255) NOT NULL,
    emergency_contact_name VARCHAR(150) NOT NULL,
    emergency_contact_phone VARCHAR(30) NOT NULL,
    id_type VARCHAR(32) NOT NULL CHECK (id_type IN ('national_id', 'passport')),
    id_number VARCHAR(100) NOT NULL,
    license_number VARCHAR(100) NOT NULL,
    application_status VARCHAR(16) NOT NULL DEFAULT 'pending' CHECK (application_status IN ('pending', 'approved', 'rejected')),
    review_notes TEXT,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP NULL,
    reviewed_by INTEGER NULL,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (reviewed_by) REFERENCES users(id) ON DELETE SET NULL
);

-- 4. Vehicle Details
CREATE TABLE IF NOT EXISTS vehicles (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    driver_profile_id INTEGER NOT NULL UNIQUE,
    make VARCHAR(100) NOT NULL,
    model VARCHAR(100) NOT NULL,
    production_year INTEGER NOT NULL,
    color VARCHAR(50) NOT NULL,
    seating_capacity INTEGER NOT NULL,
    license_plate VARCHAR(30) NOT NULL UNIQUE,
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE CASCADE
);

-- 5. Driver Verification Document Uploads
CREATE TABLE IF NOT EXISTS driver_documents (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    driver_profile_id INTEGER NOT NULL,
    document_type VARCHAR(32) NOT NULL CHECK (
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
    file_url VARCHAR(500) NOT NULL,
    uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE CASCADE
);

-- 6. Saved User Locations (Home, Work, Places)
CREATE TABLE IF NOT EXISTS saved_locations (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    label VARCHAR(50) NOT NULL,
    address VARCHAR(255) NOT NULL,
    latitude DECIMAL(10, 7) NULL,
    longitude DECIMAL(10, 7) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 7. Rides & Fare Proposals Table
CREATE TABLE IF NOT EXISTS rides (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    rider_id INTEGER NOT NULL,
    driver_profile_id INTEGER NULL,
    pickup_address VARCHAR(255) NOT NULL,
    dropoff_address VARCHAR(255) NOT NULL,
    pickup_lat DECIMAL(10, 7) NULL,
    pickup_lng DECIMAL(10, 7) NULL,
    dropoff_lat DECIMAL(10, 7) NULL,
    dropoff_lng DECIMAL(10, 7) NULL,
    proposed_fare DECIMAL(10, 2) NOT NULL,
    final_agreed_fare DECIMAL(10, 2) NULL,
    boarding_pin CHAR(4) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'searching' CHECK (status IN ('searching', 'accepted', 'in_transit', 'completed', 'cancelled')),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMP NULL,
    completed_at TIMESTAMP NULL,
    FOREIGN KEY (rider_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE SET NULL
);

-- 8. Driver Fare Bids & Counter-Offers
CREATE TABLE IF NOT EXISTS ride_bids (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ride_id INTEGER NOT NULL,
    driver_profile_id INTEGER NOT NULL,
    bid_amount DECIMAL(10, 2) NOT NULL,
    notes VARCHAR(255) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'rejected')),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (ride_id) REFERENCES rides(id) ON DELETE CASCADE,
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE CASCADE
);

-- 9. Trip Ratings & Reviews
CREATE TABLE IF NOT EXISTS ratings (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ride_id INTEGER NOT NULL UNIQUE,
    rider_id INTEGER NOT NULL,
    driver_profile_id INTEGER NOT NULL,
    rating_score INTEGER NOT NULL CHECK (rating_score BETWEEN 1 AND 5),
    feedback_text TEXT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (ride_id) REFERENCES rides(id) ON DELETE CASCADE,
    FOREIGN KEY (rider_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (driver_profile_id) REFERENCES driver_profiles(id) ON DELETE CASCADE
);
