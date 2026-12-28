package com.packagedfoodstore.inventory;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "stock_issues")
public class StockIssue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "issue_code", nullable = false, unique = true, length = 50)
    private String issueCode;

    @Column(name = "issue_date", nullable = false)
    private LocalDateTime issueDate;

    @Column(name = "issue_type", nullable = false, length = 30)
    private String issueType;

    @Column(name = "note", length = 500, columnDefinition = "NVARCHAR(500)")
    private String note;

    protected StockIssue() {
        // Constructor dành cho JPA
    }

    public StockIssue(String issueCode, String issueType, String note) {
        this.issueCode = issueCode;
        this.issueType = issueType;
        this.note = note;
        this.issueDate = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getIssueCode() {
        return issueCode;
    }

    public LocalDateTime getIssueDate() {
        return issueDate;
    }

    public String getIssueType() {
        return issueType;
    }

    public String getNote() {
        return note;
    }
}
