package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.dto.AdmissionChange;
import com.eldercare.dto.AdmissionEnrollment;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.AdmissionRepository;
import com.eldercare.utils.Database;
import com.eldercare.utils.SepayConfig;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;

import static com.eldercare.utils.Jdbc.transaction;

/**
 * Admission workflow, from the family's request to check-in.
 *
 * <pre>
 * PENDING --verify--> UNDER_REVIEW --approve--> APPROVED --reserve--> ROOM_SELECTED --draft-->
 * WAITING_CONTRACT_APPROVAL --approveContract--> WAITING_CONFIRMATION --confirm--> CONFIRMED --checkIn--> ADMITTED
 * </pre>
 * Side paths: requestDocuments/supplement (NEEDS_DOCUMENTS), reject (REJECTED), reviseContract (CONTRACT_CHANGES).
 */
public final class AdmissionService {
    private static final Set<String> CONTRACT_VISIBLE_TO_FAMILY = Set.of("WAITING_CONFIRMATION", "CONFIRMED", "ADMITTED");

    private final AdmissionRepository admissions = new AdmissionRepository();
    private final AdmissionPaymentService payments = new AdmissionPaymentService();

    // ---- Reading ----

    /** Families see their own requests, managers see verified ones, staff see all. */
    public List<Map<String, Object>> list(Account account) throws SQLException {
        try (var connection = Database.connect()) {
            return switch (account.role()) {
                case FAMILY -> admissions.listByFamily(connection, account.id());
                case MANAGER -> admissions.listVerified(connection);
                case STAFF -> admissions.listAll(connection);
                default -> throw new SecurityException();
            };
        }
    }

    /** Room types and active services offered on the request form. */
    public Map<String, Object> catalog() throws SQLException {
        try (var connection = Database.connect()) {
            return Map.of("roomTypes", admissions.roomTypes(connection), "services", admissions.activeServices(connection));
        }
    }

    public List<Map<String, Object>> notifications(int family) throws SQLException {
        try (var connection = Database.connect()) {
            return admissions.notifications(connection, family);
        }
    }

    public List<Map<String, Object>> inventory() throws SQLException {
        try (var connection = Database.connect()) {
            return admissions.bedInventory(connection);
        }
    }

    /** Everything shown on one request page. What is included depends on the role and the status. */
    public Map<String, Object> detail(Account account, int id) throws SQLException {
        try (var connection = Database.connect()) {
            var request = visibleRequest(connection, account, id, false);
            var details = admissions.details(connection, id);
            details.putAll(request);
            details.put("services", admissions.requestServices(connection, id));
            Object status = request.get("status");
            if (account.role() != Role.FAMILY || CONTRACT_VISIBLE_TO_FAMILY.contains(status)) {
                details.put("contract", admissions.latestContract(connection, id));
            }
            if (account.role() == Role.STAFF && "APPROVED".equals(status)) {
                details.put("beds", admissions.availableBeds(connection, request.get("roomTypeId")));
            }
            if ("ADMITTED".equals(status)) {
                details.put("examination", admissions.initialExamination(connection, request.get("elderlyId")));
            }
            if (Set.of("CONFIRMED", "ADMITTED").contains(status)) {
                var initialPayment = payments.initialInvoice(connection, id, false);
                AdmissionPaymentService.enrichSepay(initialPayment, SepayConfig.fromEnvironment());
                details.put("initialPayment", initialPayment);
            }
            return details;
        }
    }

    // ---- Rooms and beds ----

    /** Adds a bed, creating the floor and room when needed. A room cannot hold more beds than its type allows. */
    public void addBed(String building, int floor, String room, String bed, int roomType) throws SQLException {
        transaction(connection -> {
            var type = admissions.roomTypeCapacity(connection, roomType);
            if (type.isEmpty()) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            var location = admissions.lockFloor(connection, building, floor);
            int floorId = location.isEmpty() ? admissions.insertFloor(connection, building, floor) : (Integer) location.get("id");
            if (!location.isEmpty() && !"ACTIVE".equals(location.get("status"))) {
                throw new IllegalStateException(Message.FLOOR_INACTIVE);
            }
            var existing = admissions.lockRoom(connection, floorId, room);
            if (!existing.isEmpty() && (!Integer.valueOf(roomType).equals(existing.get("type"))
                    || !"AVAILABLE".equals(existing.get("status")))) {
                throw new IllegalStateException(Message.ROOM_CONFLICT);
            }
            int roomId = existing.isEmpty() ? admissions.insertRoom(connection, floorId, room, roomType) : (Integer) existing.get("id");
            if (admissions.countBeds(connection, roomId) >= (Integer) type.get("maxBeds")) {
                throw new IllegalStateException(Message.ROOM_FULL);
            }
            if (admissions.bedExists(connection, roomId, bed)) {
                throw new IllegalStateException(Message.BED_EXISTS);
            }
            admissions.insertBed(connection, roomId, bed);
            return null;
        });
    }

    // ---- New request ----

    /** Creates the elderly profile, the family link and the request. Only a family member can do this. */
    public int create(Account account, AdmissionEnrollment form) throws SQLException {
        if (account.role() != Role.FAMILY) {
            throw new SecurityException();
        }
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        if (form.birth().isAfter(today) || form.starts().isBefore(today) || !form.ends().isAfter(form.starts())) {
            throw new IllegalArgumentException(Message.ADMISSION_DATES_INCONSISTENT);
        }
        return transaction(connection -> {
            if (!admissions.roomTypeExists(connection, form.roomType())) {
                throw new IllegalArgumentException(Message.ROOM_TYPE_INVALID);
            }
            int elderly = admissions.insertElderly(connection, form);
            admissions.insertFamilyRelationship(connection, account.id(), elderly, form);
            int id = admissions.insertRequest(connection, elderly, account.id(), form);
            for (int service : form.services()) {
                if (admissions.insertRequestService(connection, id, service) != 1) {
                    throw new IllegalArgumentException(Message.SERVICE_UNAVAILABLE);
                }
            }
            return id;
        });
    }

    // ---- Workflow ----

    /**
     * Applies one workflow action and moves the request to its next status.
     * Returns the keys of uploaded files that were replaced, so the caller can delete them after commit.
     */
    public List<String> advance(Account account, int id, AdmissionChange change) throws SQLException {
        return transaction(connection -> {
            var current = visibleRequest(connection, account, id, true);
            String status = (String) current.get("status");
            int elderly = (Integer) current.get("elderlyId");
            int family = (Integer) current.get("familyId");
            var replacedFiles = new ArrayList<String>();
            String next;
            switch (change.action()) {
                case "supplement" -> {
                    require(account, Role.FAMILY, status, "NEEDS_DOCUMENTS");
                    if (admissions.verificationDocument(connection, family, elderly) instanceof String key) {
                        replacedFiles.add(key);
                    }
                    admissions.replaceVerificationDocument(connection, family, elderly, change.proof());
                    if (change.medical() != null) {
                        if (current.get("medical") instanceof String key) {
                            replacedFiles.add(key);
                        }
                        admissions.setMedicalDocument(connection, id, change.medical());
                    }
                    admissions.setReviewNote(connection, id, null);
                    next = "PENDING";
                }
                case "verify", "requestDocuments" -> {
                    require(account, Role.STAFF, status, "PENDING");
                    boolean verified = change.action().equals("verify");
                    admissions.setVerification(connection, family, elderly, verified ? "VERIFIED" : "REJECTED", account.id());
                    admissions.setReviewNote(connection, id, change.note());
                    if (!verified) {
                        notifyFamily(connection, family, id, Message.NOTICE_DOCUMENTS_NEEDED, change.note());
                    }
                    next = verified ? "UNDER_REVIEW" : "NEEDS_DOCUMENTS";
                }
                case "approve", "reject" -> {
                    require(account, Role.MANAGER, status, "UNDER_REVIEW");
                    boolean approved = change.action().equals("approve");
                    admissions.recordReview(connection, id, account.id(), change.note());
                    notifyFamily(connection, family, id,
                            approved ? Message.NOTICE_ADMISSION_APPROVED : Message.NOTICE_ADMISSION_REJECTED, change.note());
                    next = approved ? "APPROVED" : "REJECTED";
                }
                case "reserve" -> {
                    require(account, Role.STAFF, status, "APPROVED");
                    reserveBed(connection, account.id(), id, current, change.bed());
                    next = "ROOM_SELECTED";
                }
                case "draft" -> {
                    require(account, Role.STAFF, status, "ROOM_SELECTED", "CONTRACT_CHANGES");
                    draftContract(connection, account.id(), id, change.note());
                    next = "WAITING_CONTRACT_APPROVAL";
                }
                case "approveContract", "reviseContract" -> {
                    require(account, Role.MANAGER, status, "WAITING_CONTRACT_APPROVAL");
                    boolean approved = change.action().equals("approveContract");
                    checked(admissions.reviewContract(connection, id, approved ? "APPROVED" : "CHANGES_REQUIRED",
                            approved ? account.id() : null, approved ? LocalDateTime.now(CenterTime.ZONE) : null,
                            change.note()));
                    if (approved) {
                        notifyFamily(connection, family, id, Message.NOTICE_CONTRACT_APPROVED, Message.NOTICE_CONTRACT_APPROVED_BODY);
                    }
                    next = approved ? "WAITING_CONFIRMATION" : "CONTRACT_CHANGES";
                }
                case "confirm" -> {
                    require(account, Role.FAMILY, status, "WAITING_CONFIRMATION");
                    checked(admissions.confirmContract(connection, id));
                    next = "CONFIRMED";
                }
                case "checkIn" -> {
                    require(account, Role.STAFF, status, "CONFIRMED");
                    checkIn(connection, id, current);
                    notifyFamily(connection, family, id, Message.NOTICE_ADMITTED, Message.NOTICE_ADMITTED_BODY);
                    next = "ADMITTED";
                }
                default -> throw new IllegalArgumentException(Message.INVALID_ACTION);
            }
            checked(admissions.setStatus(connection, id, next));
            return replacedFiles;
        });
    }

    /** Holds a free bed of the requested room type for this stay. */
    private void reserveBed(Connection connection, int staff, int id, Map<String, Object> request, int bed) throws SQLException {
        if (!LocalDate.now(CenterTime.ZONE).isBefore(LocalDate.parse(request.get("ends").toString()))) {
            throw new IllegalStateException(Message.STAY_EXPIRED);
        }
        if (admissions.reserveBed(connection, bed, request.get("roomTypeId")) != 1) {
            throw new IllegalStateException(Message.BED_UNAVAILABLE);
        }
        admissions.insertReservedStay(connection, request.get("elderlyId"), id, bed, staff, request.get("starts"), request.get("ends"));
        admissions.setRequestedBed(connection, id, bed);
    }

    /** Resubmits a returned contract, or creates the first one. Fees come from the room type and agreed services. */
    private void draftContract(Connection connection, int staff, int id, String terms) throws SQLException {
        if (admissions.resubmitContract(connection, id, terms) == 1) {
            return;
        }
        checked(admissions.insertContract(connection, id, staff, "EC-" + UUID.randomUUID(), terms));
    }

    /**
     * Check-in is allowed only during the confirmed stay and after the first invoice is fully paid.
     * Marks the bed occupied, activates the stay and asks managers to book the initial examination.
     */
    private void checkIn(Connection connection, int id, Map<String, Object> request) throws SQLException {
        var now = LocalDateTime.now(CenterTime.ZONE).withNano(0);
        LocalDate ends = LocalDate.parse(request.get("ends").toString());
        if (now.toLocalDate().isBefore(LocalDate.parse(request.get("starts").toString())) || !now.toLocalDate().isBefore(ends)) {
            throw new IllegalStateException(Message.CHECK_IN_OUTSIDE_STAY);
        }
        if (!Boolean.TRUE.equals(payments.initialInvoice(connection, id, true).get("paid"))) {
            throw new IllegalStateException(Message.CHECK_IN_UNPAID);
        }
        checked(admissions.occupyBed(connection, request.get("bedId")));
        checked(admissions.activateStay(connection, id, now));
        admissions.activateElderly(connection, request.get("elderlyId"));
        admissions.notifyManagers(connection, Message.NOTICE_EXAM_NEEDED,
                Message.NOTICE_EXAM_NEEDED_BODY.formatted(admissions.elderlyName(connection, request.get("elderlyId"))));
    }

    private void notifyFamily(Connection connection, int family, int id, String title, String note) throws SQLException {
        admissions.insertNotification(connection, family, title,
                Message.NOTICE_ADMISSION_PREFIX + id + (note == null || note.isBlank() ? "." : ": " + note));
    }

    /**
     * Loads a request the account may see. A family member sees only their own requests and a manager
     * does not see requests that staff have not verified. Anything else looks like a missing request.
     */
    private Map<String, Object> visibleRequest(Connection connection, Account account, int id, boolean lock)
            throws SQLException {
        var row = admissions.findRequest(connection, id, lock);
        if (row.isEmpty() || account.role() == Role.FAMILY && !row.get("familyId").equals(account.id())
                || account.role() == Role.MANAGER && Constants.UNVERIFIED_ADMISSIONS.contains(row.get("status"))) {
            throw new NoSuchElementException();
        }
        return row;
    }

    /** The action must come from this role while the request is in one of these statuses. */
    private static void require(Account account, Role role, String status, String... valid) {
        if (account.role() != role) {
            throw new SecurityException();
        }
        if (!Set.of(valid).contains(status)) {
            throw new IllegalStateException(Message.ADMISSION_WRONG_STEP);
        }
    }

    /** Exactly one row must have changed; otherwise someone else changed the request first. */
    private static void checked(int changed) {
        if (changed != 1) {
            throw new IllegalStateException(Message.ADMISSION_CHANGED);
        }
    }
}
