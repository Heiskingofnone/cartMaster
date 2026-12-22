# Database Structure — `pos_store.db`

## Overview

- **Database engine:** SQLite (inspected with SQLite 3.51.2)
- **File:** `pos_store.db` in the project root (application URL: `jdbc:sqlite:pos_store.db`; the actual file depends on the application's working directory)
- **Schema source:** the current on-disk database, inspected read-only. This describes the file as it exists now, including differences from schema definitions in application code.
- **Tables:** 11
- **Views:** none
- **Foreign-key integrity check:** clean at inspection time (`PRAGMA foreign_key_check` returned no violations)
- **Data counts:** included below as a snapshot; counts will change as the application is used.

The application enables SQLite foreign-key enforcement on each connection. SQLite foreign-key enforcement is connection-scoped, so other tools/connections must enable it explicitly (for example, `PRAGMA foreign_keys = ON`).

## Entity relationship map

```mermaid
erDiagram
    USERS ||--o{ SALE : processes
    STORES ||--o{ SALE : records
    SALE ||--o{ SALE_ITEMS : contains
    PRODUCT ||--o{ SALE_ITEMS : sold_as
    CATEGORY ||--o{ PRODUCT : legacy_category
    PRODUCT ||--o{ PRODUCT_CATEGORIES : categorized_as
    CATEGORY ||--o{ PRODUCT_CATEGORIES : includes
    STORES ||--o{ STORE_INVENTORY : stocks
    PRODUCT ||--o{ STORE_INVENTORY : stocked_as
    STORES ||--o{ INVENTORY_TRANSFERS : source_or_destination
    PRODUCT ||--o{ INVENTORY_TRANSFERS : transferred
    USERS o|--o{ INVENTORY_TRANSFERS : creates
    STORES ||--o{ STORE_STAFF : staffed_by
    USERS ||--o{ STORE_STAFF : assigned_to
    ORGANIZATIONS o|--o{ STORES : owns
```

`ORGANIZATIONS.owner_user_id` is not a declared foreign key to `USERS`. `PRODUCT.category_id` remains as a legacy single-category reference alongside the many-to-many `PRODUCT_CATEGORIES` join table.

## Tables

Notation: `PK` = primary key; `FK` = foreign key; `NN` = NOT NULL. Defaults and checks below reflect the database file inspected.

### `USERS` — 4 rows

| Column | Type | Constraints / default |
|---|---|---|
| `user_id` | BLOB | PK, NN |
| `first_name` | TEXT | NN |
| `last_name` | TEXT | NN |
| `email` | TEXT | NN |
| `password` | TEXT | NN |
| `role` | TEXT | NN, CHECK in `ADMIN`, `MANAGER`, `CASHIER` |
| `phone_number` | TEXT | nullable |
| `is_active` | INTEGER | NN, DEFAULT `1`, CHECK in `0`, `1` |
| `created_at` | TEXT | NN, DEFAULT `CURRENT_TIMESTAMP` |
| `updated_at` | TEXT | NN, DEFAULT `CURRENT_TIMESTAMP` |
| `last_signed_in` | TEXT | nullable |

No unique constraint or index is declared for `email` in the inspected database.

### `ORGANIZATIONS` — 0 rows

| Column | Type | Constraints / default |
|---|---|---|
| `org_name` | TEXT | NN |
| `org_id` | TEXT | PK |
| `owner_user_id` | TEXT | NN; no FK declared |
| `industry` | TEXT | NN, DEFAULT `'RETAIL'` |
| `subscription_plan` | TEXT | DEFAULT `'FREE'` |
| `subscription_status` | TEXT | DEFAULT `'ACTIVE'` |
| `max_stores_allowed` | INTEGER | DEFAULT `1` |
| `is_active` | INTEGER | DEFAULT `1` |
| `created_at` | TEXT | NN, DEFAULT `CURRENT_TIMESTAMP` |
| `updated_at` | TEXT | NN, DEFAULT `CURRENT_TIMESTAMP` |
| `country` | TEXT | NN |

### `STORES` — 2 rows

| Column | Type | Constraints / default |
|---|---|---|
| `store_name` | TEXT | NN |
| `store_id` | TEXT | PK, NN |
| `location` | TEXT | NN |
| `inventory_id` | TEXT | nullable; no FK declared |
| `date_opened` | TEXT | NN, DEFAULT `CURRENT_TIMESTAMP` |
| `currency` | TEXT | NN, CHECK in `GHS`, `NGN`, `USD` |
| `org_id` | TEXT | nullable, FK → `ORGANIZATIONS.org_id` |
| `is_warehouse` | INTEGER | NN, DEFAULT `0` |

In the current file, `is_warehouse` has **no CHECK constraint**. Application source's fresh-table DDL includes a `0`/`1` check, but existing/migrated files may not; this document reflects the actual database. The `org_id` FK has default `NO ACTION` behavior.

### `CATEGORY` — 7 rows

| Column | Type | Constraints / default |
|---|---|---|
| `category_id` | TEXT | PK, DEFAULT `hex(randomblob(4))` |
| `category_name` | TEXT | NN |

### `PRODUCT` — 8 rows

| Column | Type | Constraints / default |
|---|---|---|
| `product_id` | TEXT | PK, DEFAULT `hex(randomblob(6))` |
| `product_name` | TEXT | NN |
| `category_id` | TEXT | nullable, FK → `CATEGORY.category_id` |
| `price` | DECIMAL(10,2) | NN |
| `quantity` | INTEGER | NN; legacy aggregate stock total |
| `image_path` | TEXT | nullable |
| `cost_price` | DECIMAL(10,2) | NN, DEFAULT `0` |
| `sku` | TEXT | nullable |
| `is_archived` | INTEGER | NN, DEFAULT `0`; no CHECK constraint in current file |

Per-store stock is held in `STORE_INVENTORY`; triggers synchronize the sum of those quantities back to `PRODUCT.quantity`.

### `PRODUCT_CATEGORIES` — 9 rows

| Column | Type | Constraints / default |
|---|---|---|
| `product_id` | TEXT | PK (composite, part 1), NN, FK → `PRODUCT.product_id` ON DELETE CASCADE |
| `category_id` | TEXT | PK (composite, part 2), NN, FK → `CATEGORY.category_id` ON DELETE CASCADE |

A product/category pair can appear only once. Deleting a referenced product or category cascades to its join rows.

### `SALE` — 385 rows

| Column | Type | Constraints / default |
|---|---|---|
| `sale_id` | TEXT | PK, NN, DEFAULT `hex(randomblob(4))` |
| `user_id` | BLOB | nullable, FK → `USERS.user_id` |
| `sale_date` | TEXT | NN, DEFAULT `CURRENT_TIMESTAMP` |
| `total_amount` | DECIMAL(10,2) | NN |
| `store_id` | TEXT | nullable, FK → `STORES.store_id` |

### `SALE_ITEMS` — 920 rows

| Column | Type | Constraints / default |
|---|---|---|
| `sale_item_id` | TEXT | PK, DEFAULT `hex(randomblob(4))` |
| `sale_id` | TEXT | nullable, FK → `SALE.sale_id` |
| `product_id` | TEXT | nullable, FK → `PRODUCT.product_id` |
| `quantity` | INTEGER | NN |
| `unit_price` | DECIMAL(10,2) | NN |
| `cost_price_at_sale` | DECIMAL(10,2) | nullable; cost snapshot at sale time |

### `STORE_INVENTORY` — 9 rows

| Column | Type | Constraints / default |
|---|---|---|
| `store_id` | TEXT | composite PK (part 1), NN, FK → `STORES.store_id` ON DELETE CASCADE |
| `product_id` | TEXT | composite PK (part 2), NN, FK → `PRODUCT.product_id` ON DELETE CASCADE |
| `quantity` | INTEGER | NN, DEFAULT `0`, CHECK `>= 0` |
| `updated_at` | TEXT | NN, DEFAULT `CURRENT_TIMESTAMP` |

Each store/product pair has at most one stock record.

### `INVENTORY_TRANSFERS` — 2 rows

| Column | Type | Constraints / default |
|---|---|---|
| `transfer_id` | TEXT | PK, NN, DEFAULT `hex(randomblob(16))` |
| `from_store_id` | TEXT | NN, FK → `STORES.store_id` |
| `to_store_id` | TEXT | NN, FK → `STORES.store_id` |
| `product_id` | TEXT | NN, FK → `PRODUCT.product_id` |
| `quantity` | INTEGER | NN, CHECK `> 0` |
| `created_by` | BLOB | nullable, FK → `USERS.user_id` |
| `transfer_date` | TEXT | NN, DEFAULT `CURRENT_TIMESTAMP` |
| `note` | TEXT | nullable |

Table-level check: `from_store_id <> to_store_id`. The foreign keys use default `NO ACTION` delete/update behavior.

### `STORE_STAFF` — 2 rows

| Column | Type | Constraints / default |
|---|---|---|
| `store_id` | TEXT | composite PK (part 1), NN, FK → `STORES.store_id` ON DELETE CASCADE |
| `user_id` | BLOB | composite PK (part 2), NN, FK → `USERS.user_id` ON DELETE CASCADE |
| `assigned_at` | TEXT | NN, DEFAULT `CURRENT_TIMESTAMP` |

A user/store assignment is unique. Triggers additionally limit cashiers to one store.

## Indexes

These are the non-primary-key indexes found in the current database:

| Index | Table | Columns |
|---|---|---|
| `SALE_store_date_idx` | `SALE` | `(store_id, sale_date)` |
| `STORE_INVENTORY_product_idx` | `STORE_INVENTORY` | `(product_id)` |
| `STORE_STAFF_user_idx` | `STORE_STAFF` | `(user_id)` |

SQLite also creates unique `sqlite_autoindex_*` indexes to implement each table's primary key (including composite primary keys). No other explicit indexes were found.

## Triggers

| Trigger | Table / event | Effect |
|---|---|---|
| `STORE_INVENTORY_after_insert` | AFTER INSERT on `STORE_INVENTORY` | Recalculates the matching `PRODUCT.quantity` as the sum of that product's store quantities. |
| `STORE_INVENTORY_after_update` | AFTER UPDATE OF `quantity` on `STORE_INVENTORY` | Recalculates the matching `PRODUCT.quantity` as the sum of that product's store quantities. |
| `STORE_INVENTORY_after_delete` | AFTER DELETE on `STORE_INVENTORY` | Recalculates the matching `PRODUCT.quantity` as the sum of that product's remaining store quantities. |
| `STORE_STAFF_cashier_single_shop` | BEFORE INSERT on `STORE_STAFF` | Aborts if the user is a cashier already assigned to any store. |
| `USERS_cashier_single_shop` | BEFORE UPDATE OF `role` on `USERS` | Aborts when assigning the cashier role to a user with more than one store assignment. |

## Important modeling notes

- Prices and monetary amounts are declared `DECIMAL(10,2)`. SQLite applies type affinity rather than enforcing fixed-precision decimal storage; application code should handle monetary precision appropriately.
- There is no declared unique constraint on `USERS.email` or `PRODUCT.sku` in the current database.
- `ORGANIZATIONS.owner_user_id` and `STORES.inventory_id` are not backed by foreign keys.
- `SALE.user_id`, `SALE.store_id`, `SALE_ITEMS.sale_id`, and `SALE_ITEMS.product_id` are nullable in the current schema.
- `PRODUCT.quantity` is a denormalized aggregate synchronized by store-inventory triggers for insert/update/delete events.
- The current `PRODUCT.is_archived` and `STORES.is_warehouse` columns do not have CHECK constraints in this database file, despite corresponding source definitions having checks for some fresh-database creation paths.
- Counts above were captured at documentation time and are not maintained automatically.

