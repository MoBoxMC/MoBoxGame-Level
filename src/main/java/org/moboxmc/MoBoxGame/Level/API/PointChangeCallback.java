package org.moboxmc.MoBoxGame.Level.API;

/**
 * 异步积分变更回调。
 *
 * 回调在数据库线程执行，调用方不得在回调中直接操作 Bukkit 世界或实体。
 */
public interface PointChangeCallback {
    void onResult(PointChangeResult result);

    void onFailure(Throwable throwable);
}