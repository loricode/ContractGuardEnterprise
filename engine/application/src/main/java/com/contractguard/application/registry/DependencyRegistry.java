package com.contractguard.application.registry;

import com.contractguard.application.ConflictException;
import com.contractguard.application.InvalidRequestException;
import com.contractguard.application.NotFoundException;
import com.contractguard.application.UnitOfWork;
import com.contractguard.application.contract.ContractReader;
import com.contractguard.domain.analysis.FieldLocator;
import com.contractguard.domain.contract.ApiContract;
import com.contractguard.domain.contract.HttpMethod;
import com.contractguard.domain.contract.OperationKey;
import com.contractguard.domain.registry.Dependency;
import com.contractguard.domain.registry.RegisteredService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public class DependencyRegistry {

    public record Use(HttpMethod method, String path, List<String> fields, String testSuite) {
    }

    private final DependencyRepository dependencies;
    private final ServiceRepository services;
    private final ProjectRepository projects;
    private final ContractRevisionRepository revisions;
    private final ContractReader reader;
    private final UnitOfWork unitOfWork;

    public DependencyRegistry(DependencyRepository dependencies, ServiceRepository services,
                              ProjectRepository projects, ContractRevisionRepository revisions,
                              ContractReader reader, UnitOfWork unitOfWork) {
        this.dependencies = dependencies;
        this.services = services;
        this.projects = projects;
        this.revisions = revisions;
        this.reader = reader;
        this.unitOfWork = unitOfWork;
    }

    /** Sustituye lo que el consumidor usa del proveedor. Una lista vacía elimina la dependencia. */
    public List<Dependency> declare(UUID consumerId, UUID providerId, List<Use> uses) {
        if (consumerId.equals(providerId)) {
            throw new InvalidRequestException("Un servicio no puede depender de sí mismo");
        }
        return unitOfWork.execute(() -> {
            var consumer = require(consumerId);
            var provider = require(providerId);
            projects.lock(consumer.projectId(), provider.projectId());
            services.lock(consumerId); // dos declaraciones simultáneas no se mezclan
            if (!projects.find(consumer.projectId()).orElseThrow().canDependOn(provider.projectId())) {
                throw new ConflictException("Los proyectos de " + consumer.name() + " y " + provider.name()
                        + " no están relacionados. Primero hay que relacionarlos");
            }
            var declared = uses.isEmpty() ? List.<Dependency>of() : validate(consumer, provider, uses);
            dependencies.replace(consumerId, providerId, declared);
            return declared;
        });
    }

    public List<Dependency> list() {
        return unitOfWork.execute(dependencies::findAll);
    }

    public List<Dependency> usedBy(UUID consumerId) {
        return unitOfWork.execute(() -> {
            require(consumerId);
            return dependencies.findByConsumer(consumerId);
        });
    }

    public List<Dependency> usersOf(UUID providerId) {
        return unitOfWork.execute(() -> {
            require(providerId);
            return dependencies.findByProvider(providerId);
        });
    }

    private List<Dependency> validate(RegisteredService consumer, RegisteredService provider, List<Use> uses) {
        var contract = revisions.findCurrent(provider.id()).map(current -> reader.read(current.content()))
                .orElseThrow(() -> new ConflictException(provider.name() + " todavía no tiene un contrato publicado"));
        var fields = new FieldLocator(contract);
        var errors = new ArrayList<String>();
        var seen = new HashSet<OperationKey>();
        var result = new ArrayList<Dependency>();
        for (var use : uses) {
            var key = OperationKey.of(use.method(), use.path());
            var name = use.method() + " " + use.path();
            if (!seen.add(key)) {
                errors.add("Operación repetida: " + name);
            }
            errors.addAll(errorsOf(contract, fields, key, name, use.fields()));
            result.add(new Dependency(consumer.id(), provider.id(), key, use.path(),
                    use.fields().stream().distinct().sorted().toList(), use.testSuite()));
        }
        if (!errors.isEmpty()) {
            throw new InvalidRequestException(errors);
        }
        return result;
    }

    /** Un campo mal escrito ocultaría un impacto real, así que se rechaza al declararlo. */
    private static List<String> errorsOf(
            ApiContract contract, FieldLocator locator, OperationKey key, String name, List<String> fields) {
        var operation = contract.operations().get(key);
        if (operation == null) {
            return List.of("El contrato vigente no tiene la operación " + name);
        }
        var errors = new ArrayList<String>();
        for (var field : fields) {
            if (!FieldLocator.isWellFormed(field)) {
                errors.add("Campo mal formado: " + field + ". Ejemplo: response.items[].sku");
            } else if (!locator.exists(operation, field)) {
                errors.add(name + " no tiene el campo " + field);
            }
        }
        return errors;
    }

    private RegisteredService require(UUID id) {
        return services.find(id).orElseThrow(() -> new NotFoundException("No existe el servicio " + id));
    }
}
