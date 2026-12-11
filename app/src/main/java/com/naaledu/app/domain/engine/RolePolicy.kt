package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.MemberRole

/** Actions that are strictly Owner-only (CLAUDE.md §5). Everything else is open to any member. */
enum class OwnerOnlyAction {
    EDIT_GROUP,
    EDIT_WAGE,
    SET_SPECIAL_WAGE,
    DELETE_WORKER,
    DELETE_GROUP,
    REMOVE_MEMBER,
    UNMARK_PAID,
    WRITE_OFF,
}

class OwnerOnlyException(val action: OwnerOnlyAction) :
    IllegalStateException("Only the farm owner can perform $action")

object RolePolicy {
    fun isAllowed(role: MemberRole, action: OwnerOnlyAction): Boolean = role == MemberRole.OWNER

    fun requireAllowed(role: MemberRole, action: OwnerOnlyAction) {
        if (!isAllowed(role, action)) throw OwnerOnlyException(action)
    }
}
