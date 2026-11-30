package edu.cit.balacy.MaraMate.model;

public enum AccountStatus {
	ACTIVE,
	PENDING,   // organizer waiting for admin approval (FR-004)
	SUSPENDED,
	REJECTED   // organizer request declined by an administrator (FR-067)
}
