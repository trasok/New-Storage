package com.newstorage;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import com.google.common.io.BaseEncoding;

/**
 * 用 itemId + damage + NBT 签名唯一标识一个物品。NBT 签名把 ItemStack 的 tagCompound
 * 完整序列化成 base64 字符串，只有三个组件都相同才算匹配成功。
 */
public final class ItemKey {
    public final int itemId;
    public final int damage;
    public final String nbtSig;

    public ItemKey(int itemId, int damage, String nbtSig) {
        this.itemId = itemId;
        this.damage = damage;
        this.nbtSig = nbtSig == null ? "" : nbtSig;
    }

    public static ItemKey of(ItemStack stack) {
        if (stack == null) {
            return new ItemKey(0, 0, "");
        }
        return new ItemKey(stack.itemID, stack.getItemDamage(), nbtSigOf(stack));
    }

    private static String nbtSigOf(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            return "";
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(baos);
            CompressedStreamTools.write(stack.getTagCompound(), dos);
            dos.flush();
            return BaseEncoding.base64().encode(baos.toByteArray());
        } catch (IOException e) {
            return "";
        } catch (Throwable t) {
            return "";
        }
    }

    public static ItemKey parse(String text) {
        if (text == null) {
            return null;
        }
        text = text.trim();
        if (text.length() == 0) {
            return null;
        }
        try {
            // 新格式: itemId:damage:nbtSig 或 itemId:*:nbtSig
            int first = text.indexOf(':');
            if (first < 0) {
                return new ItemKey(Integer.parseInt(text), -1, "");
            }
            int second = text.indexOf(':', first + 1);
            int id = Integer.parseInt(text.substring(0, first));
            int damage;
            String nbt = "";
            if (second < 0) {
                String damageText = text.substring(first + 1);
                damage = "*".equals(damageText) ? -1 : Integer.parseInt(damageText);
            } else {
                String damageText = text.substring(first + 1, second);
                damage = "*".equals(damageText) ? -1 : Integer.parseInt(damageText);
                nbt = text.substring(second + 1);
            }
            return new ItemKey(id, damage, nbt);
        } catch (Throwable e) {
            return null;
        }
    }

    public boolean matches(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        if (stack.itemID != this.itemId) {
            return false;
        }
        if (this.damage >= 0 && stack.getItemDamage() != this.damage) {
            return false;
        }
        if (!this.nbtSig.equals(nbtSigOf(stack))) {
            return false;
        }
        return true;
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append(this.itemId).append(':');
        sb.append(this.damage < 0 ? '*' : Integer.toString(this.damage));
        if (this.nbtSig.length() > 0) {
            sb.append(':').append(this.nbtSig);
        }
        return sb.toString();
    }

    public String displayName() {
        try {
            ItemStack stack = new ItemStack(this.itemId, 1, this.damage < 0 ? 0 : this.damage);
            if (this.nbtSig.length() > 0) {
                try {
                    byte[] raw = BaseEncoding.base64().decode(this.nbtSig);
                    java.io.DataInputStream dis = new java.io.DataInputStream(new java.io.ByteArrayInputStream(raw));
                    NBTTagCompound tag = CompressedStreamTools.read(dis);
                    if (tag != null) {
                        stack.setTagCompound(tag);
                    }
                } catch (Throwable t) {
                    // 忽略：无法解码 NBT 时只显示裸物品名
                }
            }
            return stack.getDisplayName();
        } catch (Throwable t) {
            return "item:" + this.itemId;
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ItemKey)) {
            return false;
        }
        ItemKey key = (ItemKey) other;
        return key.itemId == this.itemId && key.damage == this.damage && key.nbtSig.equals(this.nbtSig);
    }

    @Override
    public int hashCode() {
        int result = this.itemId * 31 + this.damage;
        result = result * 31 + this.nbtSig.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return serialize();
    }
}
