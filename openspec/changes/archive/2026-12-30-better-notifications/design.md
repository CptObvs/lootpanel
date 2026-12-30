## Decisions

- **WebGL:** Chrome blocks it without a graphics card. The bot starts Chrome for Epic with `--ignore-gpu-blocklist`, the login browser did not. The flag only turns on software rendering, which Chrome names as such. Nothing is spoofed.
- **One choice for push and Discord:** two lists of switches would be harder to understand than useful.
- **Muted kinds are stored, not wanted ones:** a new kind reaches everyone until they turn it off.
- **Reminders are remembered per code** in `reminded_codes`, so a restart does not repeat them.

## Risks

- Epic may still refuse logins from data centres. The link that claims in the owner's own browser stays.
- The first reminder lists codes of years. It names five of them.
