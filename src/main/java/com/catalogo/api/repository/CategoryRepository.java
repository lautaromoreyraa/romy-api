package com.catalogo.api.repository;

import com.catalogo.api.domain.Category;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findByActiveTrueOrderByDisplayOrderAsc();

    // Admin listing: unlike the public one, includes inactive categories --
    // otherwise there'd be no way to see, let alone re-activate, one.
    List<Category> findAllByOrderByDisplayOrderAsc();

    // -1 (not 0/null) when the table is empty, so "next order" is always
    // maxOrder + 1 with no special-casing at the call site.
    @Query("SELECT COALESCE(MAX(c.displayOrder), -1) FROM Category c")
    int findMaxDisplayOrder();
}
