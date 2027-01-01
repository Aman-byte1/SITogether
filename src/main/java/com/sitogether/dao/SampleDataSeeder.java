package com.sitogether.dao;

import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.ResourceCategory;
import com.sitogether.enums.RoomType;
import com.sitogether.enums.StaffRole;
import com.sitogether.model.ClubGathering;
import com.sitogether.model.Event;
import com.sitogether.model.GuestSpeaker;
import com.sitogether.model.Resource;
import com.sitogether.model.Room;
import com.sitogether.model.Seminar;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.model.Workshop;
import com.sitogether.service.EventManager;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Fills an empty database with the demonstration data of SITogether:
 * four students, six staff members, the campus rooms, four events and a
 * small resource inventory.
 *
 * <p>It runs only the very first time (when the tables are still
 * empty). After that the application works with the data that was saved
 * in the database, so a coordinator's work survives restarting the
 * program.
 *
 * <p>The sample events are dated relative to the day the database is
 * created (today + 3, +6, +7 and +11 days), so the demonstration data
 * always lies in the future and appears in the "Upcoming events" lists.
 */
public class SampleDataSeeder {

    /**
     * Creates the seeder. All work happens in the static
     * {@link #seed} method, so the object itself holds no state.
     */
    public SampleDataSeeder() {
    }

    /**
     * Fills the given lists with the demonstration data in memory. The
     * caller ({@link com.sitogether.app.AppContext}) saves everything
     * into the database afterwards.
     *
     * @param students the list the students are added to
     * @param staffMembers the list the staff members are added to
     * @param rooms the list the campus rooms are added to
     * @param resources the list the demo inventory is added to
     * @param eventManager the manager the four sample events are published to
     */
    public static void seed(List<Student> students, List<Staff> staffMembers,
                            List<Room> rooms, List<Resource> resources,
                            EventManager eventManager) {
        // Students with IDs in the SIT format SIT-ST-YYYY-NNNNN.
        students.add(new Student("SIT-ST-2029-00145", "Abel Bekele", "AI", 2));
        students.add(new Student("SIT-ST-2029-00088", "Sara Tadesse", "AI", 2));
        students.add(new Student("SIT-ST-2030-00025", "Mekdes Alemu", "EE", 1));
        students.add(new Student("SIT-ST-2028-00310", "Dawit Kebede", "Space Science", 2));

        // University staff members used to demonstrate staff audiences.
        staffMembers.add(new Staff("SIT-SF-0001", "Almaz Girma", StaffRole.LIBRARIAN));
        staffMembers.add(new Staff("SIT-SF-0002", "Tolosa Bekele", StaffRole.TEACHING_ASSISTANT));
        staffMembers.add(new Staff("SIT-SF-0003", "Fatuma Ahmed", StaffRole.CHEF));
        staffMembers.add(new Staff("SIT-SF-0004", "Daniel Tesfaye", StaffRole.CAFETERIA_WORKER));
        staffMembers.add(new Staff("SIT-SF-0005", "Hiwot Abebe", StaffRole.CLEANING_WORKER));
        staffMembers.add(new Staff("SIT-SF-0006", "Samuel Kebede", StaffRole.GYM_WORKER));

        // Campus rooms: two lecture halls and the classrooms 001-008, 100-108, 200-208.
        rooms.add(new Room("Lecture Hall 1", 500, RoomType.LECTURE_HALL));
        rooms.add(new Room("Lecture Hall 2", 500, RoomType.LECTURE_HALL));
        for (int i = 1; i <= 8; i++) {
            rooms.add(new Room(String.format("Classroom %03d", i), 40, RoomType.CLASSROOM));
        }
        for (int i = 100; i <= 108; i++) {
            rooms.add(new Room(String.format("Classroom %03d", i), 40, RoomType.CLASSROOM));
        }
        for (int i = 200; i <= 208; i++) {
            rooms.add(new Room(String.format("Classroom %03d", i), 40, RoomType.CLASSROOM));
        }

        // Sample dates relative to the first run, so the events are always
        // upcoming when the demonstration data is created.
        LocalDate today = LocalDate.now();

        GuestSpeaker speaker = new GuestSpeaker("Dr. Example Guest", "Technology Research Center",
                "AI in Education", "guest@trc.edu");
        Event seminar = new Seminar("E1", "SIT AI and Technology Seminar",
                "A seminar about artificial intelligence and new technology.",
                today.plusDays(3), LocalTime.of(14, 0), LocalTime.of(15, 30),
                4, ParticipationType.MANDATORY, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), rooms.get(0), speaker);
        eventManager.publish(seminar);

        Event workshop = new Workshop("E2", "Java Programming Workshop",
                "A practical session for students learning Java programming.",
                today.plusDays(6), LocalTime.of(10, 0), LocalTime.of(12, 0),
                35, ParticipationType.OPTIONAL, EventScope.SELECTED_STUDENTS, "AI", 2,
                new ArrayList<>(), rooms.get(2), null);
        eventManager.publish(workshop);

        Event club = new ClubGathering("E3", "SIT AI Club Gathering",
                "An informal meeting for students interested in AI and technology.",
                today.plusDays(7), LocalTime.of(13, 0), LocalTime.of(14, 0),
                25, ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), rooms.get(3), null);
        eventManager.publish(club);

        // A mandatory event that includes students and staff together.
        Event townHall = new Seminar("E4", "SIT Town Hall Meeting",
                "A mandatory town hall meeting for all SIT students and staff members.",
                today.plusDays(11), LocalTime.of(9, 0), LocalTime.of(10, 30),
                10, ParticipationType.MANDATORY, EventScope.STUDENTS_AND_STAFF, "", 0,
                new ArrayList<>(), rooms.get(0), null);
        eventManager.publish(townHall);

        // Campus resource inventory (professor's comment 1): reusable
        // equipment returns to the stock after an event; consumable
        // material is deducted when it is allocated.
        resources.add(new Resource("Projector", ResourceCategory.EQUIPMENT,
                "Portable projector for presentations", 5));
        resources.add(new Resource("Microphone Set", ResourceCategory.EQUIPMENT,
                "Wireless microphone set with receiver", 10));
        resources.add(new Resource("Tablet", ResourceCategory.EQUIPMENT,
                "Tablets for interactive workshop sessions", 30));
        resources.add(new Resource("Extension Cord", ResourceCategory.EQUIPMENT,
                "Five-meter extension cords", 8));
        resources.add(new Resource("Printed Handouts", ResourceCategory.CONSUMABLE,
                "Printed handout packages for participants", 200));
    }
}
