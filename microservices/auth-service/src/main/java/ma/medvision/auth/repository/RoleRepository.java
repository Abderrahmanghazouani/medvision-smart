package ma.medvision.auth.repository;

import ma.medvision.auth.entity.NomRole;
import ma.medvision.auth.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RoleRepository extends JpaRepository<Role, Long> {

    List<Role> findByNomIn(Collection<NomRole> noms);
}
