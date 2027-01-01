/**
 * Domain model of SITogether: events, participants, rooms, registrations,
 * guest speakers and the resource inventory.
 *
 * <p>{@link com.sitogether.model.Event} is the abstract parent of the
 * three event types ({@link com.sitogether.model.Seminar}, {@link
 * com.sitogether.model.Workshop}, {@link com.sitogether.model.ClubGathering})
 * and owns the registrations, the waitlist queue and the audience rules.
 * {@link com.sitogether.model.Participant} is the shared parent of
 * {@link com.sitogether.model.Student} and {@link com.sitogether.model.Staff},
 * which each define their own eligibility rule. The resource classes
 * model the inventory of professor's comment 1: requested quantities are
 * kept on the {@link com.sitogether.model.ResourceRequest}, what could
 * really be reserved is kept on the {@link
 * com.sitogether.model.ResourceAllocation}. The model classes hold no
 * SQL and no JavaFX code.
 */
package com.sitogether.model;
