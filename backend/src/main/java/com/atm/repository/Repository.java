package com.atm.repository;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Generic Data Access Interface demonstrating Java Generics, Abstraction, and Repository Pattern.
 *
 * @param <T>  The domain entity type.
 * @param <ID> The primary key identifier type.
 */
public interface Repository<T, ID> {

    /**
     * Saves a new entity to persistent storage.
     *
     * @param entity The entity to persist.
     * @return The persisted entity with generated keys.
     * @throws SQLException On database communication failure.
     */
    T save(T entity) throws SQLException;

    /**
     * Retrieves an entity by its unique identifier.
     *
     * @param id The primary key ID.
     * @return Optional containing the entity if found, empty otherwise.
     * @throws SQLException On database communication failure.
     */
    Optional<T> findById(ID id) throws SQLException;

    /**
     * Retrieves all persistent entities.
     * Demonstrates Collections framework (List<T>).
     *
     * @return List of all entities.
     * @throws SQLException On database communication failure.
     */
    List<T> findAll() throws SQLException;

    /**
     * Updates an existing entity in persistent storage.
     *
     * @param entity The modified entity.
     * @throws SQLException On database communication failure.
     */
    void update(T entity) throws SQLException;

    /**
     * Deletes an entity by its identifier.
     *
     * @param id The entity ID to remove.
     * @return true if deleted, false otherwise.
     * @throws SQLException On database communication failure.
     */
    boolean delete(ID id) throws SQLException;
}

