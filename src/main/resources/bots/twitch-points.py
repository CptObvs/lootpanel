# -*- coding: utf-8 -*-
# Works with rdavydov/Twitch-Channel-Points-Miner-v2 and its forks: only use what all of them know.

import inspect
import json
import logging
import os
import threading
import time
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

bet_max_users = @BET_MAX_USERS@

twitch_miner = TwitchChannelPointsMiner(
    **options,
    username=@USERNAME@,
    password="unused",  # Some forks do not start without one. The login works with a code.
    claim_drops_startup=False,
    priority=[Priority.STREAK, Priority.DROPS, Priority.@PRIORITY@],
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


def write_points():
    """Keep data/points.json up to date, which LootPanel reads."""
    while True:
        time.sleep(15)
        if not twitch_miner.original_streamers:
            continue  # The points are still being loaded.
        earned = {}
        for streamer in twitch_miner.streamers:
            for reason, entry in dict(streamer.history).items():
                earned[reason] = earned.get(reason, 0) + entry["amount"]
        streamers = {
            streamer.username: {"points": streamer.channel_points, "online": streamer.is_online}
            for streamer in twitch_miner.streamers
        }
        try:
            with open("data/points.json.new", "w") as file:
                json.dump({"streamers": streamers, "earned": earned}, file)
            os.replace("data/points.json.new", "data/points.json")
        except OSError as error:
            print(f"Could not save the points: {error}")


threading.Thread(target=write_points, daemon=True).start()

twitch_miner.mine(
    @STREAMERS@,
    followers=False,
    followers_order=FollowersOrder.ASC,
)
