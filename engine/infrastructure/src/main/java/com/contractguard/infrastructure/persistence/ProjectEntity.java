package com.contractguard.infrastructure.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "project")
class ProjectEntity {

    @Id
    UUID id;
    String name;
    String description;
    UUID githubConnectionId;

    protected ProjectEntity() {
    }

    ProjectEntity(UUID id, String name, String description) {
        this.id = id;
        this.name = name;
        this.description = description;
    }
}
