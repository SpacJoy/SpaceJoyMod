package net.spacejoy.mod.compat.emc;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.core.HolderLookup;
import net.spacejoy.mod.SpaceJoyMod;

/**
 * ProjectEF 的接触面，全部走反射。
 *
 * <p>为什么不用编译期依赖：本工程的通用约定是「第三方模组只走反射或文件通道，不加编译期依赖」
 * （见 {@code mc-work-conventions}）。ProjectEF 换版本时方法签名动过不止一次
 * （{@code CustomEMCParser} 从静态 map 改成 {@code CustomEMCFile} record），
 * 硬链接会把 SpaceJoyMod 一起拖崩，反射至少能降级成「这项功能不可用」。
 *
 * <p>这里碰的每一个符号都在下面注明了出处，改动 ProjectEF 后重新核对即可：
 * <ul>
 *   <li>{@code moze_intel.projecte.emc.EMCMappingHandler#getStoredEmcValue(ItemInfo)} ——
 *       {@code src/main/java/moze_intel/projecte/emc/EMCMappingHandler.java}</li>
 *   <li>{@code moze_intel.projecte.api.ItemInfo#fromItem(Item)} / {@code itemOnly()}</li>
 *   <li>{@code moze_intel.projecte.config.CustomEMCParser#addToFile(NSSItem, long)} /
 *       {@code saveChange(HolderLookup.Provider, NSSItem, long)}</li>
 *   <li>{@code moze_intel.projecte.api.nss.NSSItem#createItem(Item)}</li>
 * </ul>
 *
 * <p>所有方法在拿不到符号时返回「不知道」而不是抛异常：EMC 兼容是锦上添花，
 * 不能让它把主流程（配方加载、世界启动）拦住。
 */
public final class ProjectEBridge {
    private static final String HANDLER = "moze_intel.projecte.emc.EMCMappingHandler";
    private static final String ITEM_INFO = "moze_intel.projecte.api.ItemInfo";
    private static final String NSS_ITEM = "moze_intel.projecte.api.nss.NSSItem";
    private static final String CUSTOM_PARSER = "moze_intel.projecte.config.CustomEMCParser";

    /** 反射查得到的三个静态句柄；null 表示 ProjectEF 版本对不上，功能整体降级。 */
    private static MethodHandle mhGetStoredEmc;
    private static MethodHandle mhItemInfoFromItem;
    private static MethodHandle mhItemInfoItemOnly;
    private static MethodHandle mhNssCreateItem;
    private static MethodHandle mhCustomAddToFile;
    /** {@code addToFile} 查不到时退回 {@code saveChange}（后者多一个 HolderLookup 参数）。 */
    private static MethodHandle mhCustomSaveChange;
    private static Method mLookup;

    private static boolean resolved;
    private static boolean available;

    private ProjectEBridge() {
    }

    /**
     * 解析一次并缓存。加载时机由调用方决定 —— 故意不在 static 初始化里做：
     * ProjectEF 的类要等它自己初始化完才能安全反射，而 {@code onInitialize} 阶段它可能还没到。
     */
    public static synchronized boolean isAvailable() {
        if (!resolved) {
            resolve();
        }
        return available;
    }

    private static void resolve() {
        resolved = true;
        try {
            ClassLoader cl = ProjectEBridge.class.getClassLoader();
            Class<?> handler = Class.forName(HANDLER, true, cl);
            Class<?> itemInfo = Class.forName(ITEM_INFO, true, cl);
            Class<?> nssItem = Class.forName(NSS_ITEM, true, cl);
            Class<?> parser = Class.forName(CUSTOM_PARSER, true, cl);
            Class<?> itemClass = Class.forName("net.minecraft.world.item.Item", true, cl);

            MethodHandles.Lookup lookup = MethodHandles.lookup();

            Method getStored = handler.getDeclaredMethod("getStoredEmcValue", itemInfo);
            getStored.setAccessible(true);
            mhGetStoredEmc = lookup.unreflect(getStored);

            Method fromItem = itemInfo.getDeclaredMethod("fromItem", itemClass);
            fromItem.setAccessible(true);
            mhItemInfoFromItem = lookup.unreflect(fromItem);

            Method itemOnly = itemInfo.getDeclaredMethod("itemOnly");
            itemOnly.setAccessible(true);
            mhItemInfoItemOnly = lookup.unreflect(itemOnly);

            Method createItem = nssItem.getDeclaredMethod("createItem", itemClass);
            createItem.setAccessible(true);
            mhNssCreateItem = lookup.unreflect(createItem);

            // addToFile 是纯内存改动，saveChange 才落盘。优先用 saveChange（一步到位），
            // 它要多传一个 HolderLookup —— 那个只有在有 server 时才拿得到，见 hasValueNow。
            try {
                Method addToFile = parser.getDeclaredMethod("addToFile", nssItem, long.class);
                addToFile.setAccessible(true);
                mhCustomAddToFile = lookup.unreflect(addToFile);
            } catch (NoSuchMethodException ignored) {
                // 新版 ProjectEF 可能把 addToFile 收成私有或改名，下面还有 saveChange 兜底。
            }
            try {
                Method saveChange = parser.getDeclaredMethod("saveChange", HolderLookup.Provider.class, nssItem, long.class);
                saveChange.setAccessible(true);
                mhCustomSaveChange = lookup.unreflect(saveChange);
            } catch (NoSuchMethodException ignored) {
                // 同上，双向兜底：哪个有就用哪个。
            }

            available = mhGetStoredEmc != null && mhItemInfoFromItem != null;
            if (!available) {
                SpaceJoyMod.LOGGER.warn("[emc] ProjectEF 符号解析不全，EMC 兼容功能不可用");
            }
        } catch (Throwable t) {
            available = false;
            SpaceJoyMod.LOGGER.warn("[emc] 找不到 ProjectEF（{}），EMC 兼容功能自动禁用", t.toString());
        }
    }

    /**
     * 查一个物品当前的 EMC 值；没有值（或 ProjectEF 不可用）时返回 0。
     *
     * <p>注意这是「当前已算好的值」：在 {@code EMCRemapEvent} 触发时它才是最终值，
     * 配方加载阶段查到的可能还是上一轮的结果。
     */
    public static long lookup(java.lang.Object item) {
        if (!isAvailable()) {
            return 0;
        }
        try {
            Object info = mhItemInfoFromItem.invoke(item);
            Object infoOnly = mhItemInfoItemOnly.invoke(info);
            return (long) mhGetStoredEmc.invoke(infoOnly);
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * 往 ProjectEF 的 {@code custom_emc.json} 里写一条覆盖值。
     *
     * @param provider 服务端的注册表句柄，用来把 NSS 名字解析成真实物品；只有 {@code saveChange}
     *                 需要它，传 null 时退化为「只改内存，等 ProjectEF 自己落盘」
     * @return 是否成功写入
     */
    public static boolean addCustomEmc(java.lang.Object item, long emc, HolderLookup.Provider provider) {
        if (!isAvailable()) {
            return false;
        }
        try {
            Object nss = mhNssCreateItem.invoke(item);
            if (mhCustomSaveChange != null && provider != null) {
                Object ok = mhCustomSaveChange.invoke(provider, nss, emc);
                return Boolean.TRUE.equals(ok);
            }
            if (mhCustomAddToFile != null) {
                mhCustomAddToFile.invoke(nss, emc);
                return true;
            }
            return false;
        } catch (Throwable t) {
            SpaceJoyMod.LOGGER.warn("[emc] 写入 custom_emc 失败：{}", t.toString());
            return false;
        }
    }

    /** 诊断用：把解析状态打印出来，方便排查「为什么 EMC 功能没生效」。 */
    public static String describe() {
        if (!isAvailable()) {
            return "unavailable";
        }
        return "available(addToFile=" + (mhCustomAddToFile != null)
                + ", saveChange=" + (mhCustomSaveChange != null) + ")";
    }
}
