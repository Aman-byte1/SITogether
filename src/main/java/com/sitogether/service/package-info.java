/**
 * Business logic of SITogether.
 *
 * <p>The manager classes contain the rules of the application and work
 * on the in-memory lists that {@link com.sitogether.app.AppContext}
 * loads fresh from SQLite inside each write transaction; they contain
 * no SQL themselves. {@link com.sitogether.service.EventManager} keeps
 * the ID index and publishes events, {@link
 * com.sitogether.service.RegistrationManager} enforces the registration
 * and FIFO waitlist rules, {@link com.sitogether.service.RoomManager}
 * owns the room availability rules, {@link
 * com.sitogether.service.ResourceManager} allocates the resource
 * inventory and {@link com.sitogether.service.SchedulingManager}
 * combines the room rules into complete scheduling proposals with
 * multi-room arrangements and alternative times.
 */
package com.sitogether.service;
