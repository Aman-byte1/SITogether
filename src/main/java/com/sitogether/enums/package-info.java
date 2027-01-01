/**
 * Enumerated types used across SITogether.
 *
 * <p>Each enum value is stored in SQLite as its readable TEXT name
 * (for example {@code UPCOMING} or {@code EQUIPMENT}) and converted back
 * with {@code valueOf} when the row is loaded. The enums define the fixed
 * vocabularies of the domain: event types of life cycle and audience
 * ({@link com.sitogether.enums.EventStatus}, {@link
 * com.sitogether.enums.EventScope}, {@link
 * com.sitogether.enums.ParticipationType}, {@link
 * com.sitogether.enums.EventPriority}), registration and attendance
 * states, staff job categories, room types and the resource inventory
 * categories and states.
 */
package com.sitogether.enums;
