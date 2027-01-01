package com.packagedfoodstore.product;

import java.util.Optional;

import org.salespointframework.catalog.Product;

public interface ProductDeletionGuard {

    Optional<String> reasonNotToDelete(Product product);
}