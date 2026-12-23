# Identity and account lifecycle

## Requirements

### Requirement: Portal identity
The service SHALL authenticate through the portal IdP using the shared identity library. It SHALL use the UUID in the OIDC `sub` claim as the account id and SHALL keep only a minimal Blog-owned lifecycle row (no copied profile or credentials; display name and avatar come from the login session). It SHALL NOT provide a local password, development login or authentication bypass.

#### Scenario: First portal login
- WHEN a valid portal identity signs in for the first time
- THEN the service provisions one local account whose id is that subject
- AND creates two example posts as private drafts for the new account

### Requirement: Portal logout
The service SHALL use the shared portal logout contract: `POST /api/v1/auth/logout` invalidates the application session, expires the `SESSION` cookie and returns `{redirectUrl}` for browser navigation to the IdP end-session URL with the stored ID token hint and `/` post-logout return. If there is no session or stored ID token, `redirectUrl` SHALL be `/`. Logout SHALL be idempotent; the CSRF header is required when a session exists.

### Requirement: Account export and deletion
Account export and deletion SHALL follow the portal account lifecycle contract and shared identity library. Export SHALL be assembled from Blog-owned data contributors, SHALL never include session data, and SHALL include the user's profile, posts and likes. The JSON endpoint SHALL carry no binaries; the ZIP endpoint (`/api/v1/me/export.zip`, see the media spec) SHALL add `account.json` plus every image of the account. Account deletion SHALL permanently erase the account's Blog-owned rows, posts, post-owned media, tags and likes, end the application session, and SHALL be retryable when filesystem cleanup fails.

#### Scenario: Delete account with media
- WHEN the owner deletes their account
- THEN their Blog data is removed according to the portal erasure flow
- AND any failed disk cleanup is queued for retry

#### Scenario: Export account data
- WHEN the owner requests account export
- THEN the response is a downloadable JSON export assembled from Blog data contributors
- AND session data is excluded

#### Scenario: Export account with images
- WHEN the owner requests the ZIP export
- THEN the archive contains `account.json` and the account's images under `media/<postId>/<assetId>`

### Implementation assumptions to verify
- Public profile display fields (for example display name or avatar) have not been selected yet and SHALL not be invented by the API/UI implementation.
