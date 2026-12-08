package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import java.io.Serializable;
import java.util.UUID;

record ManagerStoreId(String managerId, UUID storeId) implements Serializable {
}
