package cf;

import arc.graphics.g2d.*;
import arc.util.*;
import mindustry.*;
import mindustry.gen.*;
import mindustry.world.*;
import mindustry.world.blocks.power.*;

public class CompactCubeBlock extends PowerNode {
    public int internalSize = 6;
    public float baseCubeHealth = 100f;

    public CompactCubeBlock(String name, int internalSize) {
        super(name);
        this.internalSize = internalSize;
        this.update = true;
        this.solid = true;
        this.destructible = true;
        this.configurable = true;
        this.maxNodes = 4;
        this.laserRange = 6f;
    }

    public class CompactCubeBuild extends PowerNodeBuild {
        public RoomManager.RoomData room;
        private long lastClickTime = 0;

        @Override
        public void created() {
            super.created();
            this.health = baseCubeHealth;
            this.maxHealth = baseCubeHealth;
        }

        @Override
        public void updateTile() {
            super.updateTile();
            // Пересчитываем HP куба: 100 базового + сумма HP всех блоков внутри комнаты
            if (room != null && timer(0, 30f)) {
                float sumHp = baseCubeHealth;
                for (int x = room.minX; x <= room.maxX; x++) {
                    for (int y = room.minY; y <= room.maxY; y++) {
                        Building b = Vars.world.build(x, y);
                        if (b != null && b.tile.x == x && b.tile.y == y) {
                            sumHp += b.maxHealth;
                        }
                    }
                }
                if (this.maxHealth != sumHp) {
                    float diff = sumHp - this.maxHealth;
                    this.maxHealth = sumHp;
                    if (diff > 0)
                        this.health += diff;
                    if (this.health > this.maxHealth)
                        this.health = this.maxHealth;
                }
            }
        }

        @Override
        public boolean configTapped() {
            long now = Time.millis();
            // Двойной клик ЛКМ (интервал меньше 350 мс)
            if (now - lastClickTime < 350) {
                lastClickTime = 0;
                if (room == null) {
                    room = RoomManager.allocateRoom(this, internalSize);
                }
                if (room != null && Vars.player != null && Vars.player.unit() != null) {
                    RoomManager.teleportIn(Vars.player.unit(), room);
                }
                return false;
            }
            lastClickTime = now;
            return false; // Не открываем стандартное меню настройки при первом клике
        }

        @Override
        public void onDestroyed() {
            // При разрушении куба снаружи удаляем его комнату
            if (room != null) {
                for (int x = room.minX - 1; x <= room.maxX + 1; x++) {
                    for (int y = room.minY - 1; y <= room.maxY + 1; y++) {
                        Tile t = Vars.world.tile(x, y);
                        if (t != null)
                            t.remove();
                    }
                }
                RoomManager.rooms.remove(room);
            }
            super.onDestroyed();
        }
    }
}
