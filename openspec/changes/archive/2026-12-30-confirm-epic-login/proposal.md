## Why

Copying the address of an empty page is the hardest step when connecting an Epic account.

## What Changes

- Epic: the user logs in at Epic and confirms, LootPanel notices it.
- Copying the address stays as the replacement if Epic refuses this way.
- GOG connects as soon as the address is pasted.

## Impact

- `epic`, `store` in the backend, the login dialog in the web app
- New endpoint `POST /stores/{store}/login/check`
