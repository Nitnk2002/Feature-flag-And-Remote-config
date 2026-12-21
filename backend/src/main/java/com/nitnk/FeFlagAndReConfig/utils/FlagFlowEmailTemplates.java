package com.nitnk.FeFlagAndReConfig.utils;

/**
 * Produces FlagFlow-themed transactional HTML and plain-text emails matching the
 * frontend design tokens (#111318 dark slate header, #0070f3 developer-blue accent,
 * #fafafa canvas, #ffffff card surface, #e5e7eb hairline borders, #171717 primary CTA).
 */
public final class FlagFlowEmailTemplates {

    private FlagFlowEmailTemplates() {
    }

    public record EmailContent(String subject, String html, String text) {
    }

    public static EmailContent buildSignupOtpEmail(String recipientName, String otpCode) {
        String safeName = escapeHtml(recipientName != null && !recipientName.isBlank() ? recipientName : "there");
        String safeOtp = escapeHtml(otpCode);

        String subject = "Your FlagFlow verification code: " + safeOtp;

        String body = """
                <div style="display:inline-block;padding:4px 10px;border-radius:6px;background-color:#e6f0ff;border:1px solid #bfd9ff;color:#0055b8;font-size:11px;font-weight:600;letter-spacing:0.04em;text-transform:uppercase;margin-bottom:16px;">
                  Email Verification &middot; One-Time Code
                </div>
                <h1 style="margin:0 0 12px 0;font-size:22px;line-height:1.3;font-weight:600;color:#171717;letter-spacing:-0.02em;">
                  Verify your email address
                </h1>
                <p style="margin:0 0 18px 0;font-size:14px;line-height:1.6;color:#4b5563;">
                  Hi %s, enter the 6-digit verification code below to finish creating your FlagFlow workspace.
                </p>
                <div style="background-color:#111318;border:1px solid #262a34;border-radius:8px;padding:18px 16px;margin:0 0 18px 0;text-align:center;">
                  <div style="font-size:11px;font-weight:600;color:#9ca3af;text-transform:uppercase;letter-spacing:0.06em;margin-bottom:8px;">
                    6-Digit Verification Code
                  </div>
                  <div style="font-family:'JetBrains Mono',ui-monospace,SFMono-Regular,Menlo,Monaco,Consolas,monospace;font-size:28px;font-weight:700;letter-spacing:0.28em;color:#f3f4f6;">
                    %s
                  </div>
                </div>
                <div style="background-color:#fffbeb;border:1px solid #fde68a;border-radius:8px;padding:12px 14px;font-size:12px;line-height:1.5;color:#92400e;">
                  This code expires in <strong>10 minutes</strong> and allows up to 5 attempts. Never share this code with anyone.
                </div>
                """.formatted(safeName, safeOtp);

        String text = """
                FlagFlow — Email Verification

                Hi %s,

                Your 6-digit FlagFlow verification code is: %s

                This code expires in 10 minutes. Never share this code with anyone.
                """.formatted(
                recipientName != null && !recipientName.isBlank() ? recipientName : "there",
                otpCode
        );

        return new EmailContent(subject, wrapLayout("Your FlagFlow verification code: " + safeOtp, body), text);
    }

    public static EmailContent buildPasswordResetEmail(String recipientName, String resetToken, String resetUrl) {
        String safeName = escapeHtml(recipientName != null && !recipientName.isBlank() ? recipientName : "there");
        String safeToken = escapeHtml(resetToken);
        String safeUrl = escapeHtml(resetUrl);

        String subject = "Reset your FlagFlow password";

        String body = """
                <div style="display:inline-block;padding:4px 10px;border-radius:6px;background-color:#e6f0ff;border:1px solid #bfd9ff;color:#0055b8;font-size:11px;font-weight:600;letter-spacing:0.04em;text-transform:uppercase;margin-bottom:16px;">
                  Security · Password Reset
                </div>
                <h1 style="margin:0 0 12px 0;font-size:22px;line-height:1.3;font-weight:600;color:#171717;letter-spacing:-0.02em;">
                  Reset your password
                </h1>
                <p style="margin:0 0 18px 0;font-size:14px;line-height:1.6;color:#4b5563;">
                  Hi %s, we received a request to reset the password for your FlagFlow workspace account. Click the button below to choose a new password.
                </p>
                <div style="margin:0 0 22px 0;">
                  <a href="%s" style="display:inline-block;background-color:#171717;color:#ffffff;text-decoration:none;font-size:13px;font-weight:600;padding:11px 20px;border-radius:6px;">
                    Reset Password &rarr;
                  </a>
                </div>
                <div style="background-color:#111318;border:1px solid #262a34;border-radius:8px;padding:14px 16px;margin:0 0 18px 0;">
                  <div style="font-size:11px;font-weight:600;color:#9ca3af;text-transform:uppercase;letter-spacing:0.05em;margin-bottom:6px;">
                    Or paste this 15-minute reset code
                  </div>
                  <div style="font-family:'JetBrains Mono',ui-monospace,SFMono-Regular,Menlo,Monaco,Consolas,monospace;font-size:13px;line-height:1.5;color:#f3f4f6;word-break:break-all;">
                    %s
                  </div>
                </div>
                <div style="background-color:#fffbeb;border:1px solid #fde68a;border-radius:8px;padding:12px 14px;font-size:12px;line-height:1.5;color:#92400e;">
                  This code expires in <strong>15 minutes</strong> and can only be used once. If you did not request a password reset, you can safely ignore this email.
                </div>
                """.formatted(safeName, safeUrl, safeToken);

        String text = """
                FlagFlow — Password Reset

                Hi %s,

                We received a request to reset your FlagFlow password.
                Open this link to set a new password:
                %s

                Or paste this 15-minute reset code:
                %s

                This code expires in 15 minutes and can only be used once. If you did not request this, ignore this email.
                """.formatted(
                recipientName != null && !recipientName.isBlank() ? recipientName : "there",
                resetUrl,
                resetToken
        );

        return new EmailContent(subject, wrapLayout("Reset your FlagFlow password", body), text);
    }

    public static EmailContent buildTeamInviteEmail(
            String orgName,
            String inviterName,
            String role,
            String inviteToken,
            String acceptUrl) {
        String safeOrg = escapeHtml(orgName != null && !orgName.isBlank() ? orgName : "FlagFlow Workspace");
        String safeInviter = escapeHtml(inviterName != null && !inviterName.isBlank() ? inviterName : "A teammate");
        String safeRole = escapeHtml(role != null && !role.isBlank() ? role.toUpperCase() : "VIEWER");
        String safeToken = escapeHtml(inviteToken);
        String safeUrl = escapeHtml(acceptUrl);

        String subject = "You're invited to join " + (orgName != null && !orgName.isBlank() ? orgName : "FlagFlow") + " on FlagFlow";

        String body = """
                <div style="display:inline-block;padding:4px 10px;border-radius:6px;background-color:#e6f0ff;border:1px solid #bfd9ff;color:#0055b8;font-size:11px;font-weight:600;letter-spacing:0.04em;text-transform:uppercase;margin-bottom:16px;">
                  Team Invitation &middot; %s
                </div>
                <h1 style="margin:0 0 12px 0;font-size:22px;line-height:1.3;font-weight:600;color:#171717;letter-spacing:-0.02em;">
                  Join %s on FlagFlow
                </h1>
                <p style="margin:0 0 18px 0;font-size:14px;line-height:1.6;color:#4b5563;">
                  <strong>%s</strong> invited you to collaborate in <strong>%s</strong> with the <code style="font-family:'JetBrains Mono',ui-monospace,monospace;font-size:12px;background:#f3f4f6;color:#171717;padding:2px 6px;border-radius:4px;border:1px solid #e5e7eb;">%s</code> role to manage feature flags, targeting rules, and remote configs.
                </p>
                <div style="margin:0 0 22px 0;">
                  <a href="%s" style="display:inline-block;background-color:#171717;color:#ffffff;text-decoration:none;font-size:13px;font-weight:600;padding:11px 20px;border-radius:6px;">
                    Accept Invitation &rarr;
                  </a>
                </div>
                <div style="background-color:#111318;border:1px solid #262a34;border-radius:8px;padding:14px 16px;margin:0 0 18px 0;">
                  <div style="font-size:11px;font-weight:600;color:#9ca3af;text-transform:uppercase;letter-spacing:0.05em;margin-bottom:6px;">
                    Invitation Token (valid for 7 days)
                  </div>
                  <div style="font-family:'JetBrains Mono',ui-monospace,SFMono-Regular,Menlo,Monaco,Consolas,monospace;font-size:13px;line-height:1.5;color:#f3f4f6;word-break:break-all;">
                    %s
                  </div>
                </div>
                <div style="background-color:#fafafa;border:1px solid #e5e7eb;border-radius:8px;padding:12px 14px;font-size:12px;line-height:1.5;color:#6b7280;">
                  This invitation expires in <strong>7 days</strong>. If you weren't expecting an invite from %s, you can ignore this email.
                </div>
                """.formatted(safeRole, safeOrg, safeInviter, safeOrg, safeRole, safeUrl, safeToken, safeInviter);

        String text = """
                FlagFlow — Team Invitation

                %s invited you to join %s on FlagFlow with the %s role.

                Accept your invitation here:
                %s

                Invitation token (valid for 7 days):
                %s
                """.formatted(
                inviterName != null && !inviterName.isBlank() ? inviterName : "A teammate",
                orgName != null && !orgName.isBlank() ? orgName : "FlagFlow Workspace",
                role != null && !role.isBlank() ? role.toUpperCase() : "VIEWER",
                acceptUrl,
                inviteToken
        );

        return new EmailContent(subject, wrapLayout("Join " + safeOrg + " on FlagFlow", body), text);
    }

    private static String wrapLayout(String preheader, String innerHtml) {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>%s</title>
                </head>
                <body style="margin:0;padding:0;background-color:#fafafa;font-family:'Inter',-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#171717;">
                  <div style="display:none;max-height:0;overflow:hidden;opacity:0;">%s</div>
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background-color:#fafafa;padding:32px 16px;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:560px;background-color:#ffffff;border:1px solid #e5e7eb;border-radius:12px;overflow:hidden;">
                          <tr>
                            <td style="height:3px;background-color:#0070f3;font-size:0;line-height:0;">&nbsp;</td>
                          </tr>
                          <tr>
                            <td style="background-color:#111318;padding:18px 24px;">
                              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0">
                                <tr>
                                  <td valign="middle">
                                    <span style="display:inline-block;width:24px;height:24px;line-height:24px;text-align:center;background-color:#ffffff;color:#111318;border-radius:6px;font-weight:700;font-size:12px;vertical-align:middle;margin-right:10px;">&#9650;</span>
                                    <span style="font-size:15px;font-weight:600;color:#f3f4f6;letter-spacing:-0.02em;vertical-align:middle;">FlagFlow</span>
                                  </td>
                                  <td align="right" valign="middle" style="font-family:'JetBrains Mono',ui-monospace,monospace;font-size:10px;color:#9ca3af;letter-spacing:0.06em;text-transform:uppercase;">
                                    Feature Flags &amp; Config
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:28px 24px;">
                              %s
                            </td>
                          </tr>
                          <tr>
                            <td style="background-color:#fafafa;border-top:1px solid #e5e7eb;padding:16px 24px;font-size:11px;line-height:1.5;color:#6b7280;">
                              Sent by <strong>FlagFlow</strong> &middot; Multi-Tenant Feature Flag &amp; Remote Config Platform
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(escapeHtml(preheader), escapeHtml(preheader), innerHtml);
    }

    static String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
