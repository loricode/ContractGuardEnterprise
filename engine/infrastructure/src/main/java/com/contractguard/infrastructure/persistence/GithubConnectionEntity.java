package com.contractguard.infrastructure.persistence;

import com.contractguard.domain.registry.GithubConnection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "github_connection")
class GithubConnectionEntity {

    @Id
    UUID id;
    String name;
    String apiUrl;
    String secretRef;

    protected GithubConnectionEntity() {
    }

    GithubConnectionEntity(GithubConnection connection) {
        this.id = connection.id();
        this.name = connection.name();
        this.apiUrl = connection.apiUrl();
        this.secretRef = connection.secretRef();
    }

    GithubConnection toDomain() {
        return new GithubConnection(id, name, apiUrl, secretRef);
    }
}
