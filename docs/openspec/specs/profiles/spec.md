# Profiles

## Requirements

### Requirement: Public author profile
An author's profile SHALL have a stable UUID-based URL. The profile SHALL be available to visitors and SHALL list only that author's published public posts. A user SHALL NOT be able to hide or open the profile as a whole; post audience controls public visibility.

#### Scenario: Public profile listing
- WHEN a visitor opens an author's profile
- THEN only published public posts are returned
- AND drafts and private posts are omitted

### Requirement: Comments are deferred
The v1 service SHALL NOT provide post comments.

### Implementation assumption to verify
- Public profile visibility is fixed: the profile is publicly addressable by author UUID and lists public published posts. The profile's editable/public fields remain undecided.
