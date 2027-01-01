package com.sitogether.gui;

import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.model.Event;
import com.sitogether.model.GuestSpeaker;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
import com.sitogether.model.ResourceRequest;
import com.sitogether.model.Room;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Builds the readable description block of one event.
 *
 * <p>It is shared by all screens so the same information is shown the
 * same way everywhere. Participants see a limited view (no participant
 * lists and no private speaker contact); coordinators and
 * administrators see the full details, including the priority and the
 * requested resources.
 */
public final class EventDetails {

    private EventDetails() {
        // no objects of this class
    }

    /**
     * Builds the details for a student or staff member, including their
     * own registration status for this event.
     *
     * @param event the event to describe
     * @param viewer the participant viewing the event
     * @return the detail block for the participant portal
     */
    public static VBox forParticipant(Event event, Participant viewer) {
        VBox box = baseDetails(event);

        box.getChildren().add(UITheme.cardText("Audience: " + event.describeAudience()));
        GuestSpeaker speaker = event.getGuestSpeaker();
        if (speaker != null) {
            box.getChildren().add(UITheme.cardText(
                    "Guest speaker: " + speaker.getName() + " (" + speaker.getOrganization() + ")"));
            box.getChildren().add(UITheme.cardText("Topic: " + speaker.getTopic()));
        }
        box.getChildren().add(UITheme.cardText("Description: " + event.getDescription()));

        if (event.getParticipationType() == ParticipationType.OPTIONAL) {
            box.getChildren().add(UITheme.cardText(
                    "Available seats: " + event.getAvailableSeats() + " of " + event.getCapacity()));
        }
        box.getChildren().add(UITheme.cardText(viewerStatus(event, viewer)));
        return box;
    }

    /**
     * Builds the full details for coordinators and administrators,
     * including the private speaker contact, the registration numbers,
     * the event priority and the requested resources with their
     * allocations.
     *
     * @param event the event to describe
     * @return the full detail block for staff views
     */
    public static VBox forOrganizer(Event event) {
        VBox box = baseDetails(event);

        box.getChildren().add(UITheme.cardText("Audience: " + event.describeAudience()));
        box.getChildren().add(UITheme.cardText(
                "Priority: " + event.getPriority().getDisplayName()
                + " | Capacity: " + event.getCapacity()
                + " | Confirmed: " + event.getConfirmedCount()
                + " | Waitlisted: " + event.getWaitlistCount()));

        GuestSpeaker speaker = event.getGuestSpeaker();
        if (speaker != null) {
            box.getChildren().add(UITheme.cardText(
                    "Guest speaker: " + speaker.getName() + " | " + speaker.getOrganization()));
            box.getChildren().add(UITheme.cardText(
                    "Topic: " + speaker.getTopic() + " | Contact: " + speaker.getContact()));
        } else {
            box.getChildren().add(UITheme.cardText("Guest speaker: none"));
        }
        if (!event.getResourceRequests().isEmpty()) {
            box.getChildren().add(UITheme.cardSectionTitle("Requested resources"));
            for (ResourceRequest request : event.getResourceRequests()) {
                box.getChildren().add(UITheme.cardText(describeResourceRequest(request)));
            }
        }
        box.getChildren().add(UITheme.cardText("Description: " + event.getDescription()));
        return box;
    }

    /**
     * Builds one readable line for a resource request, showing the
     * requested and the allocated quantity so a shortage stays visible
     * after saving, for example {@code "Tablet: requested 5, allocated 3
     * (shortage 2)"}.
     *
     * @param request the request to describe
     * @return the request described in one line
     */
    public static String describeResourceRequest(ResourceRequest request) {
        String text = request.getResource().getName() + ": requested "
                + request.getRequestedQuantity() + ", allocated "
                + request.getAllocatedQuantity();
        if (request.getShortageQuantity() > 0) {
            text += " (shortage " + request.getShortageQuantity() + ")";
        }
        return text;
    }

    /**
     * Builds the title, type, status and schedule lines that every view
     * needs, including the venue line with any additional rooms.
     *
     * @param event the event to describe
     * @return the base detail block
     */
    private static VBox baseDetails(Event event) {
        VBox box = new VBox(6);
        box.setPadding(new Insets(4));

        Label title = UITheme.cardTitle(event.getEventId() + " - " + event.getTitle());
        title.setWrapText(true);
        box.getChildren().add(title);
        box.getChildren().add(UITheme.cardText(
                "Type: " + event.getEventType()
                + " | Participation: " + event.getParticipationType()
                + " | Status: " + event.getStatus()));
        box.getChildren().add(UITheme.cardText(
                "Date: " + event.getDate()
                + " | Time: " + event.getStartTime() + " - " + event.getEndTime()));
        box.getChildren().add(UITheme.cardText(venueLine(event)));
        return box;
    }

    /**
     * Builds the venue line: the main room, plus the additional rooms
     * of a multi-room arrangement with the total capacity when the
     * coordinator approved one.
     *
     * @param event the event whose rooms are described
     * @return the venue line
     */
    private static String venueLine(Event event) {
        String text = "Venue: " + event.getRoom().getRoomName()
                + " (room capacity " + event.getRoom().getCapacity() + ")";
        if (!event.getAdditionalRooms().isEmpty()) {
            StringBuilder additional = new StringBuilder();
            for (Room room : event.getAdditionalRooms()) {
                if (additional.length() > 0) additional.append(", ");
                additional.append(room.getRoomName()).append(" (").append(room.getCapacity()).append(")");
            }
            text += " + additional rooms: " + additional
                    + " | total capacity " + event.getTotalRoomCapacity();
        }
        return text;
    }

    /**
     * Builds the one line that tells the participant where they stand
     * for this event (registered, waitlisted, closed, mandatory...).
     *
     * @param event the event the participant is looking at
     * @param viewer the participant asking
     * @return the status line for this viewer
     */
    private static String viewerStatus(Event event, Participant viewer) {
        Registration registration = event.findRegistration(viewer.getParticipantId());
        if (registration != null && registration.getStatus() == RegistrationStatus.CONFIRMED) {
            return "Your status: Registered (confirmed)";
        }
        if (registration != null) {
            return "Your status: On the waitlist (position "
                    + event.getWaitlistPosition(viewer.getParticipantId()) + ")";
        }
        if (event.getStatus() == EventStatus.CANCELLED) {
            return "This event was cancelled.";
        }
        if (event.getStatus() == EventStatus.COMPLETED) {
            return "This event is completed.";
        }
        if (event.getParticipationType() == ParticipationType.MANDATORY) {
            if (viewer.isEligibleFor(event)) {
                return "Mandatory event: eligible participants are enrolled automatically.";
            }
            return "Mandatory event. You are not in the audience for this event.";
        }
        if (!viewer.isEligibleFor(event)) {
            return "Your status: Not open to you";
        }
        return "Your status: Not registered yet";
    }
}
