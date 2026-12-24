package com.firefighters.auth;

/** Supported application operations for managing accounts and verifying their credentials. */
public interface AccountManagement {
    java.util.List<RegistrationStatus> confirmations(String username);
    RegistrationStatus requestConfirmation(String username);
    boolean verifyEmail(String username, String code);
    void register(String username, String password, String email);
    RegistrationStatus registrationStatus(String username);
    RegistrationStatus resendEmailConfirmation(String username);
    void confirmEmail(String username, String code);
    void requestPasswordRecovery(String username);
    void resetPassword(String username, String code, String newPassword);
    Profile profile(String username);
    Profile updateProfile(String username, ProfileUpdate update);
    Profile confirmEmailChange(String username, String code);
    Profile resendEmailChange(String username);
    Profile cancelEmailChange(String username);
}
