package com.microshop.auth.dto;

import com.microshop.auth.entity.Role;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

/** Body cua PUT /api/admin/users/{id}/roles, vd: {"roles":["USER","ADMIN"]}. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChangeRolesRequest {

    @NotEmpty
    private Set<Role> roles;
}
