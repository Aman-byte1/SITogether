/**
 * Data access objects for the SQLite persistence layer of SITogether.
 *
 * <p>Every DAO class moves data between one table (or a small group of
 * related tables) and the model objects; all business rules stay in the
 * {@link com.sitogether.service} classes. DAO methods either run inside
 * the caller's transaction (the {@code Connection} variants used by
 * {@link com.sitogether.app.AppContext}) or open their own short
 * transaction through {@link com.sitogether.dao.DatabaseConnection}.
 * All statements use prepared statements with bound parameters.
 */
package com.sitogether.dao;
