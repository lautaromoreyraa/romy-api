package com.catalogo.api.repository;

import com.catalogo.api.domain.Category;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findByActiveTrueOrderByDisplayOrderAsc();

    List<Category> findAllByOrderByDisplayOrderAsc();

    @Query("SELECT COALESCE(MAX(c.displayOrder), -1) FROM Category c")
    int findMaxDisplayOrder();
}
