# Lightweight points miner

Collects channel points and drops on Twitch with a few megabytes of memory, for points bots with the setting “Save memory”. Written in [Blood](https://github.com/anomalyco/blood) 0.0.30. **Not tested with a real account yet.**

| File | Content |
|---|---|
| `main.blood` | The loop: login, waiting for news, what is due |
| `points.blood` | What the miner knows, whom it watches, what LootPanel reads |
| `twitch.blood` | Requests to Twitch |
| `news.blood` | Messages from Twitch |

It reads `config.json` from LootPanel, keeps its login in `cookies` and writes `data/points.json` and `data/drops.json`. A login of the Python miner is taken over.

It neither bets nor joins chats or supports community goals.

```bash
docker build -t points .                # also runs the tests
blood test                              # with Blood installed
blood pkg lock                          # after changing package.blood
```
