# -*- coding: utf-8 -*-
# Works with rdavydov/Twitch-Channel-Points-Miner-v2 and its forks: only use what all of them know.

import inspect
import json
import logging
import os
import pickle
import threading
import time
from datetime import datetime, timezone

import requests
from TwitchChannelPointsMiner import TwitchChannelPointsMiner
from TwitchChannelPointsMiner.logger import LoggerSettings
from TwitchChannelPointsMiner.classes.Chat import ChatPresence
from TwitchChannelPointsMiner.classes.Settings import Priority, FollowersOrder
from TwitchChannelPointsMiner.classes.entities.Bet import (
    Strategy, BetSettings, Condition, OutcomeKeys, FilterCondition, DelayMode,
)
from TwitchChannelPointsMiner.classes.entities.Streamer import StreamerSettings

options = {}
if "use_hermes" in inspect.signature(TwitchChannelPointsMiner).parameters:
    options["use_hermes"] = True  # Twitch turns the old connection off. Not all forks know the new one.

login_file = "cookies/" + @USERNAME@ + ".pkl"

# Finish what was begun first, otherwise the time spent watching earns nothing. Not all forks know these two.
priority = [getattr(Priority, name) for name in (
    "WATCH_SESSION", "STREAK", "WEEKLY_REWARDS", "DROPS", @SUBSCRIBED@"@PRIORITY@",
) if hasattr(Priority, name)]

bet_max_users = @BET_MAX_USERS@

# How many points the owner is saving for, by streamer.
goals = @GOALS@

twitch_miner = TwitchChannelPointsMiner(
    **options,
    username=@USERNAME@,
    password="unused",  # Some forks do not start without one. The login works with a code.
    claim_drops_startup=False,
    priority=priority,
    enable_analytics=False,
    logger_settings=LoggerSettings(
        save=False,
        console_level=logging.INFO,
        console_username=False,
        auto_clear=True,
        time_zone="",
        file_level=logging.INFO,
        emoji=True,
        less=True,
        colored=True,
    ),
    streamer_settings=StreamerSettings(
        make_predictions=@PREDICTIONS@,
        follow_raid=@FOLLOW_RAIDS@,
        claim_drops=@CLAIM_DROPS@,
        claim_moments=True,
        watch_streak=True,
        community_goals=@COMMUNITY_GOALS@,
        chat=ChatPresence.@CHAT@,
        bet=BetSettings(
            strategy=Strategy.@BET_STRATEGY@,
            percentage=@BET_PERCENT@,
            percentage_gap=20,
            max_points=@BET_MAX_POINTS@,
            stealth_mode=True,
            delay_mode=DelayMode.FROM_END,
            delay=6,
            minimum_points=@BET_MIN_BALANCE@,
            filter_condition=None if bet_max_users is None else FilterCondition(
                by=OutcomeKeys.TOTAL_USERS,
                where=Condition.LTE,
                value=bet_max_users,
            ),
        ),
    ),
)


def leave_saved_up(streamers):
    """Skip streamers with enough points while another one still brings some. Twitch only counts two at once."""
    def is_needed(streamer):
        # Whoever has no points has not turned them on.
        points = streamer.channel_points
        return streamer.is_online and 0 < points < goals.get(streamer.username, float("inf"))

    skip = any(is_needed(streamer) for streamer in streamers)
    for streamer in streamers:
        # Not all forks know the limit. A streamer who is exactly at it is still watched.
        if streamer.username in goals and hasattr(streamer.settings, "points_limit"):
            streamer.settings.points_limit = goals[streamer.username] - 1 if skip else False


def watched_now():
    """The streams that Twitch counts at the moment, two at most. Not all forks tell."""
    return [
        streamer for streamer in twitch_miner.streamers
        if streamer.is_online and getattr(streamer.stream, "watch_session_state", None)
    ]


def campaign_now(watched):
    """The drops that one of these streams brings next, if there are some and this fork tells."""
    try:
        for streamer in watched:
            for campaign in filter(None, map(twitch_miner.campaigns.get, streamer.stream.campaigns)):
                if not campaign.progressable(False):
                    continue
                return {
                    "name": campaign.name,
                    "game_name": campaign.game.display_name if campaign.game else "",
                    "ends_at": campaign.end_at.isoformat(),
                    "drops": [
                        {
                            "benefits": [{"name": drop.benefit or drop.name}],
                            "current_minutes": drop.current_minutes_watched,
                            "required_minutes": drop.minutes_required,
                            "is_claimed": drop.is_claimed,
                        }
                        for drop in campaign.drops.values()
                    ],
                }
    except Exception:  # Other forks work differently, and the points are more important.
        pass
    return None


def write_points():
    """Keep data/points.json up to date, which LootPanel reads."""
    while True:
        time.sleep(15)
        if not twitch_miner.original_streamers:
            continue  # The points are still being loaded.
        leave_saved_up(twitch_miner.streamers)
        earned = {}
        for streamer in twitch_miner.streamers:
            for reason, entry in dict(streamer.history).items():
                earned[reason] = earned.get(reason, 0) + entry["amount"]
        streamers = {
            streamer.username: {"points": streamer.channel_points, "online": streamer.is_online}
            for streamer in twitch_miner.streamers
        }
        watched = watched_now()
        now = {"watching": [streamer.username for streamer in watched], "campaign": campaign_now(watched)}
        try:
            with open("data/points.json.new", "w") as file:
                json.dump({"streamers": streamers, "earned": earned, **now}, file)
            os.replace("data/points.json.new", "data/points.json")
        except OSError as error:
            print(f"Could not save the points: {error}")


def record_drops():
    """Note claimed drops in data/drops.json, which LootPanel reads. The miner itself only logs them."""
    try:
        from TwitchChannelPointsMiner.classes.systems.Drops import DropsSystem as claimer
    except ImportError:  # Older forks
        from TwitchChannelPointsMiner.classes.Twitch import Twitch as claimer
    claim_drop = getattr(claimer, "claim_drop", None)
    if claim_drop is None:
        print("Could not find out how this miner claims drops, so they are not listed")
        return
    try:
        with open("data/drops.json") as file:
            entries = [entry for entry in json.load(file)["entries"] if entry["id"]]
    except (OSError, ValueError, KeyError, TypeError):  # Missing or damaged
        entries = []

    def note(system, drop):
        if any(entry["id"] == drop.drop_instance_id for entry in entries):
            return
        campaign = next(
            (found for found in getattr(system, "campaigns", {}).values() if drop.id in found.drops), None
        )
        game = getattr(campaign, "game", None)
        entries.append({
            "id": drop.drop_instance_id,
            "claimed_at": datetime.now(timezone.utc).isoformat(),
            "drop_name": drop.name,
            "benefits": [drop.benefit] if drop.benefit else [],
            "campaign": getattr(campaign, "name", ""),
            "game": getattr(game, "display_name", ""),
        })
        del entries[:-100]
        with open("data/drops.json.new", "w") as file:
            json.dump({"entries": entries}, file)
        os.replace("data/drops.json.new", "data/drops.json")

    def claim_and_note(self, drop, *args, **kwargs):
        claimed = claim_drop(self, drop, *args, **kwargs)
        if claimed is True:
            try:
                note(self, drop)
            except Exception as error:  # Must not keep the miner from claiming the next one.
                print(f"Could not note the drop: {error}")
        return claimed

    claimer.claim_drop = claim_and_note


def forget_revoked_login():
    """Without this, the miner goes on with a login that Twitch does not accept any more and earns nothing."""
    try:
        with open(login_file, "rb") as file:
            token = next(cookie["value"] for cookie in pickle.load(file) if cookie["name"] == "auth-token")
        answer = requests.get(
            "https://id.twitch.tv/oauth2/validate", headers={"Authorization": f"OAuth {token}"}, timeout=30
        )
        if answer.status_code != 401:
            return False  # Also while Twitch has problems: a login is not lost because of them.
        os.remove(login_file)
    except Exception as error:  # Its text could contain the login.
        if not isinstance(error, FileNotFoundError):
            print(f"Could not check the login: {type(error).__name__}")
        return False
    print("Twitch does not accept the login any more")
    return True


def watch_login():
    """End the miner when it needs a new code. Docker starts it again, and then it asks for one."""
    time.sleep(30 * 60)  # So long is a code valid. The miner itself would wait for the old one forever.
    if not os.path.exists(login_file) and not twitch_miner.original_streamers:
        print("Nobody has entered the code, so there will be a new one")
        os._exit(1)
    while not forget_revoked_login():
        time.sleep(60 * 60)
    os._exit(1)


record_drops()
forget_revoked_login()
threading.Thread(target=watch_login, daemon=True).start()
threading.Thread(target=write_points, daemon=True).start()

twitch_miner.mine(
    @STREAMERS@,
    followers=False,
    followers_order=FollowersOrder.ASC,
)
