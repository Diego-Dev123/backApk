package com.appdiev.ApiRest.models;

import com.appdiev.ApiRest.models.id.UserRoleId;
import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name= "user_has_roles")
public class UserHasRoles {

    @EmbeddedId
    private UserRoleId id = new UserRoleId();

    // fuera de equals/hashCode/toString: User -> roles -> User entraría en recursión
    @ManyToOne
    @MapsId("userId")
    @lombok.EqualsAndHashCode.Exclude
    @lombok.ToString.Exclude
    @JoinColumn(name = "id_user")
    private User user;

    @ManyToOne
    @MapsId("roleId")
    @lombok.EqualsAndHashCode.Exclude
    @lombok.ToString.Exclude
    @JoinColumn(name = "id_rol")
    private Role role;

    public UserHasRoles(){}

    public UserHasRoles(User user, Role role){
        this.user = user;
        this.role = role;
        this.id = new UserRoleId(user.getId(), role.getId());

    }

}
