package org.moboxmc.MoBoxGame.Level.api;

/**
 * 积分数据访问异常。
 */
public class PointsException extends Exception {
    private static final long serialVersionUID = 1L;

    public PointsException(String message) {
        super(message);
    }

    public PointsException(String message,Throwable cause) {
        super(message,cause);
    }
}