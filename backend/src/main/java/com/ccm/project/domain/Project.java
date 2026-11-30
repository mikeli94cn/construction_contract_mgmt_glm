package com.ccm.project.domain;

import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Project aggregate root. All changes to a project and its members go through this
 * class, which enforces the business rules:
 * <ul>
 *   <li>only ACTIVE projects can be modified (details, members, membership roles);</li>
 *   <li>a project always keeps at least one {@link ProjectRole#MANAGER};</li>
 *   <li>a user is a member at most once;</li>
 *   <li>planned end date is not before the start date; the budget is never negative;</li>
 *   <li>status transitions: ACTIVE → COMPLETED / CANCELLED, COMPLETED → ACTIVE.</li>
 * </ul>
 */
@Entity
@Table(name = "project")
@EntityListeners(AuditingEntityListener.class)
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Tenant scope (decision A8). The organization is referenced by id only. */
    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(nullable = false, length = 32)
    private String code;

    @Column(nullable = false, length = 128)
    private String name;

    /** Project owner — the client / employer commissioning the works. */
    @Column(length = 128)
    private String owner;

    @Column(length = 255)
    private String location;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "planned_end_date")
    private LocalDate plannedEndDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ProjectStatus status = ProjectStatus.ACTIVE;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "amount", column = @Column(name = "budget", precision = 18, scale = 2)),
            @AttributeOverride(name = "currencyCode", column = @Column(name = "budget_currency", length = 3))
    })
    private Money budget;

    @Column(length = 1000)
    private String description;

    @Version
    @Column(nullable = false)
    private Long version;

    @CreatedBy
    @Column(name = "created_by", length = 64)
    private String createdBy;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedBy
    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectMember> members = new ArrayList<>();

    protected Project() {
    }

    public Project(Long organizationId) {
        if (organizationId == null) {
            throw new IllegalArgumentException("organizationId must not be null");
        }
        this.organizationId = organizationId;
    }

    // -- details ---------------------------------------------------------------------------

    /** Replaces the editable details (only while ACTIVE). Blank optional fields become null. */
    public void updateDetails(String code, String name, String owner, String location,
                              LocalDate startDate, LocalDate plannedEndDate, Money budget, String description) {
        requireActive();
        if (startDate != null && plannedEndDate != null && plannedEndDate.isBefore(startDate)) {
            throw BusinessException.validation("plannedEndDate must not be before startDate");
        }
        if (budget != null && budget.isNegative()) {
            throw BusinessException.validation("budget must not be negative");
        }
        this.code = requireText(code, "code");
        this.name = requireText(name, "name");
        this.owner = blankToNull(owner);
        this.location = blankToNull(location);
        this.startDate = startDate;
        this.plannedEndDate = plannedEndDate;
        this.budget = budget;
        this.description = blankToNull(description);
    }

    // -- membership ------------------------------------------------------------------------

    public ProjectMember addMember(Long userId, ProjectRole role) {
        requireActive();
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (role == null) {
            throw new IllegalArgumentException("role must not be null");
        }
        if (hasMember(userId)) {
            throw new BusinessException(ErrorCodes.DUPLICATE, "User %d is already a member of this project".formatted(userId));
        }
        ProjectMember member = new ProjectMember(this, userId, role);
        members.add(member);
        return member;
    }

    public void removeMember(Long userId) {
        requireActive();
        ProjectMember member = requireMember(userId);
        if (member.isManager()) {
            requireAnotherManager(member);
        }
        members.remove(member);
    }

    public void changeMemberRole(Long userId, ProjectRole role) {
        requireActive();
        if (role == null) {
            throw new IllegalArgumentException("role must not be null");
        }
        ProjectMember member = requireMember(userId);
        if (member.isManager() && role != ProjectRole.MANAGER) {
            requireAnotherManager(member);
        }
        member.changeRole(role);
    }

    public Optional<ProjectMember> findMember(Long userId) {
        return userId == null ? Optional.empty()
                : members.stream().filter(m -> userId.equals(m.getUserId())).findFirst();
    }

    public boolean hasMember(Long userId) {
        return findMember(userId).isPresent();
    }

    public boolean hasMemberWithRole(Long userId, ProjectRole role) {
        return findMember(userId).map(m -> m.getRole() == role).orElse(false);
    }

    /** The user's project role, or null when not a member. */
    public ProjectRole membershipRoleOf(Long userId) {
        return findMember(userId).map(ProjectMember::getRole).orElse(null);
    }

    public long countMembersWithRole(ProjectRole role) {
        return members.stream().filter(m -> m.getRole() == role).count();
    }

    private ProjectMember requireMember(Long userId) {
        return findMember(userId).orElseThrow(() -> new BusinessException(ErrorCodes.NOT_FOUND,
                "User %d is not a member of this project".formatted(userId)));
    }

    private void requireAnotherManager(ProjectMember manager) {
        if (countMembersWithRole(ProjectRole.MANAGER) <= 1) {
            throw new BusinessException(ErrorCodes.INVALID_STATE,
                    "A project must keep at least one manager: assign another manager first");
        }
    }

    // -- status ----------------------------------------------------------------------------

    /** Rejects any modification of a project that is no longer ACTIVE. */
    public void requireActive() {
        if (status != ProjectStatus.ACTIVE) {
            throw new BusinessException(ErrorCodes.INVALID_STATE,
                    "Project is %s and can no longer be modified".formatted(status));
        }
    }

    /**
     * Applies a status transition. Setting the current status again is a no-op.
     * ACTIVE → COMPLETED / CANCELLED, COMPLETED → ACTIVE (reopen); CANCELLED is final.
     */
    public void changeStatus(ProjectStatus target) {
        if (target == null) {
            throw new IllegalArgumentException("target status must not be null");
        }
        if (target == status) {
            return;
        }
        switch (status) {
            case ACTIVE -> { /* both COMPLETED and CANCELLED are reachable */ }
            case COMPLETED -> {
                if (target != ProjectStatus.ACTIVE) {
                    throw new BusinessException(ErrorCodes.INVALID_STATE,
                            "A completed project can only be reopened");
                }
            }
            case CANCELLED -> throw new BusinessException(ErrorCodes.INVALID_STATE,
                    "A cancelled project is final");
        }
        status = target;
    }

    // -- helpers ---------------------------------------------------------------------------

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw BusinessException.validation("Project %s must not be blank".formatted(field));
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    // -- accessors -------------------------------------------------------------------------

    public Long getId() {
        return id;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getOwner() {
        return owner;
    }

    public String getLocation() {
        return location;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getPlannedEndDate() {
        return plannedEndDate;
    }

    public ProjectStatus getStatus() {
        return status;
    }

    public Money getBudget() {
        return budget;
    }

    public String getDescription() {
        return description;
    }

    public Long getVersion() {
        return version;
    }

    public List<ProjectMember> getMembers() {
        return members;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
