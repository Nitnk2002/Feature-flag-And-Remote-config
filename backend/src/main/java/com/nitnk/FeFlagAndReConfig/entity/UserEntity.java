package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "users")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserEntity {
    @Id
    private String id;
    private String name;

    @Indexed(unique = true)
    private String username; // used as login identifier

    @Indexed(unique = true, sparse = true)
    private String email; // normalized lowercase email

    private String password;
    private String companyName;
    private UserRole role;
    private boolean emailVerified;

    @Indexed
    private String orgId;

    @CreatedDate
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt;
}
