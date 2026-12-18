package com.booking.domain;

import com.booking.exception.InvalidBookingStatusException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    private Provider provider;

    // DB enforces (service_id, provider_id) -> services(id, provider_id),
    // so the service must belong to the same provider.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private ServiceOffering service;

    // DB enforces (staff_id, provider_id) -> provider_staff(id, provider_id).
    // Overlapping active bookings are prevented per staff member.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false)
    private ProviderStaff staff;

    // Snapshot of the service at booking time.
    @Column(name = "service_name", nullable = false)
    private String serviceName;

    @Column(name = "service_duration_minutes", nullable = false)
    private int serviceDurationMinutes;

    @Column(name = "total_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalPrice;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status = BookingStatus.PENDING;

    @Column(columnDefinition = "text")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Booking() {
    }

    /** Creates a PENDING booking, snapshotting name, duration and price from the service. */
    public Booking(User customer, ServiceOffering service, ProviderStaff staff, Instant startsAt) {
        if (!Objects.equals(staff.getProvider().getId(), service.getProvider().getId())) {
            throw new IllegalArgumentException("Staff and service must belong to the same provider");
        }
        this.customer = customer;
        this.provider = service.getProvider();
        this.service = service;
        this.staff = staff;
        this.serviceName = service.getName();
        this.serviceDurationMinutes = service.getDurationMinutes();
        this.totalPrice = service.getPrice();
        this.currency = service.getCurrency();
        this.startsAt = startsAt;
        this.endsAt = startsAt.plusSeconds(service.getDurationMinutes() * 60L);
    }

    /** PENDING → CONFIRMED. Done by the provider side. */
    public void confirm() {
        if (status != BookingStatus.PENDING) {
            throw new InvalidBookingStatusException(status, BookingStatus.CONFIRMED);
        }
        status = BookingStatus.CONFIRMED;
    }

    /** PENDING or CONFIRMED → CANCELLED. Frees the slot. */
    public void cancel() {
        if (!status.blocksSlot()) {
            throw new InvalidBookingStatusException(status, BookingStatus.CANCELLED);
        }
        status = BookingStatus.CANCELLED;
    }

    public Long getId() { return id; }
    public User getCustomer() { return customer; }
    public Provider getProvider() { return provider; }
    public ServiceOffering getService() { return service; }
    public ProviderStaff getStaff() { return staff; }
    public String getServiceName() { return serviceName; }
    public int getServiceDurationMinutes() { return serviceDurationMinutes; }
    public BigDecimal getTotalPrice() { return totalPrice; }
    public String getCurrency() { return currency; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public BookingStatus getStatus() { return status; }
    public void setStatus(BookingStatus status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
