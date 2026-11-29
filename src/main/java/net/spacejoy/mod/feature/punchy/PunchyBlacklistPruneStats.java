package net.spacejoy.mod.feature.punchy;

/**
 * 记录本次启动剪 Punchy 黑名单时实际扫到多少条、剔掉多少条。
 *
 * <p>剪枝本身在 {@code PunchyConfigSanitizeMixin} 里做，但那个类只在装了 Punchy 时才加载，
 * 配置界面的提示文案又要读这个数字，所以单独放一个普通类当接线柱。
 *
 * <p>只认第一次完整扫描的理由：{@code sanitize} 一次启动会被调很多次，
 * 第一次过后入参已经是剪干净的列表，后面的调用只会看到「0 条要剔」，
 * 让它覆盖就会永远显示 0。这里保留扫到条数最多的那一次。
 */
public final class PunchyBlacklistPruneStats {
    private static boolean recorded;
    private static volatile int scanned;
    private static volatile int pruned;

    private PunchyBlacklistPruneStats() {
    }

    public static synchronized void record(int total, int dropped) {
        if (recorded && total <= scanned) {
            return;
        }
        recorded = true;
        scanned = total;
        pruned = dropped;
    }

    /** 开关关着、或 Punchy 还没载入配置时为 false，此时提示文案不带数字。 */
    public static boolean hasRecord() {
        return recorded;
    }

    public static int getScanned() {
        return scanned;
    }

    public static int getPruned() {
        return pruned;
    }

    public static int getKept() {
        return Math.max(0, scanned - pruned);
    }
}
