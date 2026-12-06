package com.sitogether.gui;

import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.model.Event;
import com.sitogether.model.GuestSpeaker;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

// EventDetails builds the readable description block of one event.
// It is shared by all screens so the same information is shown the same
// way everywhere. Participants see a limited view (no participant lists
// and no private speaker contact); coordinators and administrators see
// the full details.
public final class EventDetails {

    private EventDetails() {
        // no objects of this class
    }

    // Details for a student or staff member, including their own
    // registration status for this event.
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

    // Full details for coordinators and administrators, including the
    // private speaker contact and the registration numbers.
    public static VBox forOrganizer(Event event) {
        VBox box = baseDetails(event);

        box.getChildren().add(UITheme.cardText("Audience: " + event.describeAudience()));
        box.getChildren().add(UITheme.cardText(
                "Capacity: " + event.getCapacity()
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
        box.getChildren().add(UITheme.cardText("Description: " + event.getDescription()));
        return box;
    }

    // The title, type, status and schedule lines that every view needs.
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
        box.getChildren().add(UITheme.cardText(
                "Venue: " + event.getRoom().getRoomName()
                + " (room capacity " + event.getRoom().getCapacity() + ")"));
        return box;
    }

    // One line that tells the participant where they stand for this event.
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
