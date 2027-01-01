/**
 * Custom unchecked exceptions of SITogether.
 *
 * <p>All exceptions extend {@link com.sitogether.exception.SitogetherException},
 * so the GUI can catch every application problem with a single catch
 * block, while each subclass lets a caller react to the specific
 * situation: an unknown event, a registration rule violation, a room
 * booking conflict or a database failure. Messages are written for
 * normal users and are shown directly in the interface, never with a
 * stack trace.
 */
package com.sitogether.exception;
