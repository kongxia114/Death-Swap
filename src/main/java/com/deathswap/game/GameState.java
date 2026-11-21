package com.deathswap.game;

/**
 * 游戏状态机。
 *
 * <pre>
 * IDLE ──(人数达标/管理员)──▶ COUNTDOWN ──(倒计时结束)──▶ RUNNING
 *   ▲                            │                          │
 *   └────(取消/人数不足)──────────┘◀────(结束/人数不足)──────┘
 * </pre>
 */
public enum GameState {

    /** 空闲，等待开局条件 */
    IDLE("空闲"),

    /** 等待玩家加入（90 秒），人数达标后进入倒计时 */
    WAITING("等待中"),

    /** 开局倒计时中 */
    COUNTDOWN("倒计时"),

    /** 游戏进行中 */
    RUNNING("进行中");

    private final String displayName;

    GameState(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isActive() {
        return this != IDLE;
    }
}
