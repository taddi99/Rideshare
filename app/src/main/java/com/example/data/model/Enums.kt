package com.example.data.model

enum class UserRole(val dbValue: String, val label: String) {
  RIDER("rider", "Rider"),
  DRIVER("driver", "Driver"),
  ADMIN("admin", "Admin");

  companion object {
    fun fromDb(value: String): UserRole = entries.firstOrNull { it.dbValue == value } ?: RIDER
  }
}

enum class IdType(val dbValue: String, val label: String) {
  NATIONAL_ID("national_id", "National ID"),
  PASSPORT("passport", "Passport");

  companion object {
    fun fromDb(value: String): IdType = entries.firstOrNull { it.dbValue == value } ?: NATIONAL_ID
  }
}

enum class ApplicationStatus(val dbValue: String, val label: String) {
  PENDING("pending", "Pending Review"),
  APPROVED("approved", "Approved"),
  REJECTED("rejected", "Rejected");

  companion object {
    fun fromDb(value: String): ApplicationStatus =
      entries.firstOrNull { it.dbValue == value } ?: PENDING
  }
}

enum class DocumentType(val dbValue: String, val label: String) {
  IDENTITY_PHOTO("identity_photo", "National ID / Passport"),
  DRIVERS_LICENSE_FRONT("drivers_license_front", "Driver's License (Front)"),
  DRIVERS_LICENSE_BACK("drivers_license_back", "Driver's License (Back)"),
  VEHICLE_LOGBOOK("vehicle_logbook", "Vehicle Logbook"),
  VEHICLE_INSURANCE("vehicle_insurance", "Vehicle Insurance"),
  DRIVER_PHOTO("driver_photo", "Driver Portrait"),
  VEHICLE_PHOTO("vehicle_photo", "Vehicle Exterior");

  companion object {
    fun fromDb(value: String): DocumentType =
      entries.firstOrNull { it.dbValue == value } ?: IDENTITY_PHOTO
  }
}

enum class RideStatus(val dbValue: String, val label: String) {
  SEARCHING("searching", "Searching Drivers"),
  ACCEPTED("accepted", "Driver Assigned"),
  IN_TRANSIT("in_transit", "In Transit"),
  COMPLETED("completed", "Completed"),
  CANCELLED("cancelled", "Cancelled");

  companion object {
    fun fromDb(value: String): RideStatus = entries.firstOrNull { it.dbValue == value } ?: SEARCHING
  }
}

enum class BidStatus(val dbValue: String, val label: String) {
  PENDING("pending", "Pending"),
  ACCEPTED("accepted", "Accepted"),
  REJECTED("rejected", "Declined");

  companion object {
    fun fromDb(value: String): BidStatus = entries.firstOrNull { it.dbValue == value } ?: PENDING
  }
}

enum class WorkspaceTab(val label: String) {
  AUTH("Auth & OTP"),
  RIDER("Rider"),
  DRIVER("Driver"),
  ADMIN("Admin"),
}
