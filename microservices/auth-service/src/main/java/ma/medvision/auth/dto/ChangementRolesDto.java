package ma.medvision.auth.dto;

import jakarta.validation.constraints.NotEmpty;
import ma.medvision.auth.entity.NomRole;

import java.util.Set;

public record ChangementRolesDto(@NotEmpty Set<NomRole> roles) {
}
