package cn.edu.swu.edusystem.auth;

import jakarta.persistence.*;

@Entity @Table(name="users")
public class UserAccount {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="user_id") private Long id;
 @Column(nullable=false,unique=true,length=30) private String username;
 @Column(name="password_hash",nullable=false) private String passwordHash;
 @Column(nullable=false,columnDefinition="ENUM('admin','student','teacher')") private String role;
 @Column(name="account_status",nullable=false,columnDefinition="ENUM('active','disabled')") private String accountStatus;
 public Long getId(){return id;} public String getUsername(){return username;} public String getPasswordHash(){return passwordHash;} public String getRole(){return role;} public String getAccountStatus(){return accountStatus;}
}
