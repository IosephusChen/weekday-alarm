package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import androidx.core.graphics.Insets;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * 边到边位移判据的守门（2026-12-02）。
 *
 * <p>{@link EdgeToEdge} 的价值就在「布局原 padding + 系统栏 inset」这一句算术——写错了
 * 内容要么被状态栏压住、要么多留一条白边，而这些在代码里看不出来、只有真机截图才现形。
 * 这条把判据抽成纯函数钉死，改坏立刻红。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class EdgeToEdgeTest {

    @Test
    public void insetPadding_addsInsetOnTopOfBase() {
        Insets bars = Insets.of(10, 20, 30, 40); // left top right bottom
        int[] p = EdgeToEdge.insetPadding(14, 8, 14, 8, bars);
        assertArrayEquals(new int[]{24, 28, 44, 48}, p);
    }

    @Test
    public void insetPadding_nullInsetsKeepsBase() {
        int[] p = EdgeToEdge.insetPadding(14, 8, 14, 8, null);
        assertArrayEquals(new int[]{14, 8, 14, 8}, p);
    }

    @Test
    public void insetPadding_zeroInsetsKeepsBase() {
        int[] p = EdgeToEdge.insetPadding(0, 0, 0, 0, Insets.of(0, 0, 0, 0));
        assertArrayEquals(new int[]{0, 0, 0, 0}, p);
    }

    /** 只加不减：即便某侧 inset 为 0，布局原本写的 padding 也不能被抹掉（否则内容贴边）。 */
    @Test
    public void insetPadding_neverShrinksBase() {
        Insets onlyTop = Insets.of(0, 20, 0, 0);
        int[] p = EdgeToEdge.insetPadding(14, 8, 14, 8, onlyTop);
        assertEquals("左内距不能被 inset 冲掉", 14, p[0]);
        assertEquals("上内距 = 原值 + 状态栏", 28, p[1]);
    }
}
