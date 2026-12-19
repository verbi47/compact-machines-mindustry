package cf;

import arc.graphics.g2d.*;
import arc.math.geom.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import mindustry.game.*;
import arc.util.io.*;
import mindustry.*;
import mindustry.ctype.*;
import mindustry.gen.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.*;
import mindustry.world.blocks.power.*;

public class SpatialPortBlock extends PowerNode {
    public boolean isInput = true; // true = ввод в куб, false = вывод наружу

    public SpatialPortBlock(String name, boolean isInput) {
        super(name);
        this.isInput = isInput;
        this.size = 1;
        this.update = true;
        this.solid = true;
        this.destructible = true;
        this.configurable = true;
        this.hasItems = true;
        this.hasLiquids = true;
        this.hasPower = true;
        this.itemCapacity = 10;
        this.liquidCapacity = 30f;
        this.maxNodes = 2;
        this.laserRange = 5f;
        this.outputsPower = true;
        this.consumesPower = false;

        // Конфигурация фильтра: можно выбрать любой Item или Liquid (или null для
        // сброса)
        config(Item.class, (SpatialPortBuild build, Item item) -> {
            build.filterItem = item;
            build.filterLiquid = null;
        });
        config(Liquid.class, (SpatialPortBuild build, Liquid liquid) -> {
            build.filterLiquid = liquid;
            build.filterItem = null;
        });
        configClear((SpatialPortBuild build) -> {
            build.filterItem = null;
            build.filterLiquid = null;
        });
    }

    @Override
    public boolean canPlaceOn(Tile tile, Team team, int rotation) {
        if (tile == null)
            return false;
        RoomManager.RoomData room = RoomManager.getRoomAtTile(tile.x, tile.y);
        // Порт можно ставить ТОЛЬКО внутри комнаты и ТОЛЬКО у стены (не в углах и не в
        // центре)
        return room != null && room.getWallSideForPort(tile.x, tile.y) != -1;
    }

    public class SpatialPortBuild extends PowerNodeBuild {
        public Item filterItem = null;
        public Liquid filterLiquid = null;

        @Override
        public void updateTile() {
            super.updateTile();

            RoomManager.RoomData room = RoomManager.getRoomAtTile(tile.x, tile.y);
            if (room == null || room.ownerCube == null || !room.ownerCube.isValid())
                return;

            // Синхронизация энергии с внешним кубом
            if (room.ownerCube.power != null && this.power != null && room.ownerCube.power.graph != this.power.graph) {
                room.ownerCube.power.graph.addGraph(this.power.graph);
            }

            // Определяем сторону стены (0=право, 1=верх, 2=лево, 3=низ) и внешний тайл у
            // куба
            int side = room.getWallSideForPort(tile.x, tile.y);
            if (side == -1)
                return;

            Tile outsideTile = room.getMappedOutsideTile(tile.x, tile.y, side);
            if (outsideTile == null)
                return;

            // Направление внутрь комнаты от стены
            int inDir = (side + 2) % 4;
            Tile insideNeighbor = tile.nearby(inDir);

            if (isInput) {
                // ВВОД: забираем с внешнего конвейера/трубы -> толкаем внутрь комнаты
                Building extBuild = outsideTile.build;
                if (extBuild != null) {
                    pullItemsFrom(extBuild);
                    pullLiquidsFrom(extBuild);
                }
                if (insideNeighbor != null && insideNeighbor.build != null) {
                    pushItemsTo(insideNeighbor.build);
                    pushLiquidsTo(insideNeighbor.build);
                }
            } else {
                // ВЫВОД: забираем изнутри комнаты -> выталкиваем на внешний конвейер/трубу
                if (insideNeighbor != null && insideNeighbor.build != null) {
                    pullItemsFrom(insideNeighbor.build);
                    pullLiquidsFrom(insideNeighbor.build);
                }
                if (outsideTile.build != null) {
                    pushItemsTo(outsideTile.build);
                    pushLiquidsTo(outsideTile.build);
                }
            }
        }

        private boolean allowsItem(Item item) {
            if (item == null)
                return false;
            if (filterLiquid != null)
                return false; // Выбран фильтр жидкости
            return filterItem == null || filterItem == item;
        }

        private boolean allowsLiquid(Liquid liquid) {
            if (liquid == null)
                return false;
            if (filterItem != null)
                return false; // Выбран фильтр предмета
            return filterLiquid == null || filterLiquid == liquid;
        }

        private void pullItemsFrom(Building source) {
            if (source.items == null || items.total() >= itemCapacity)
                return;
            for (Item item : Vars.content.items()) {
                if (allowsItem(item) && source.items.has(item)) {
                    source.items.remove(item, 1);
                    items.add(item, 1);
                    break;
                }
            }
        }

        private void pushItemsTo(Building target) {
            if (items.total() == 0)
                return;
            for (Item item : Vars.content.items()) {
                if (items.has(item) && target.acceptItem(this, item)) {
                    target.handleItem(this, item);
                    items.remove(item, 1);
                    break;
                }
            }
        }

        private void pullLiquidsFrom(Building source) {
            if (source.liquids == null)
                return;
            Liquid current = source.liquids.current();
            if (current != null && allowsLiquid(current) && source.liquids.get(current) > 0.1f) {
                float space = liquidCapacity - liquids.get(current);
                float amount = Math.min(space, Math.min(source.liquids.get(current), 2f));
                if (amount > 0.01f) {
                    source.liquids.remove(current, amount);
                    liquids.add(current, amount);
                }
            }
        }

        private void pushLiquidsTo(Building target) {
            Liquid current = liquids.current();
            if (current != null && liquids.get(current) > 0.01f && target.acceptLiquid(this, current)) {
                float amount = Math.min(liquids.get(current), 2f);
                target.handleLiquid(this, current, amount);
                liquids.remove(current, amount);
            }
        }

        @Override
        public boolean acceptItem(Building source, Item item) {
            return allowsItem(item) && items.total() < itemCapacity;
        }

        @Override
        public boolean acceptLiquid(Building source, Liquid liquid) {
            return allowsLiquid(liquid) && liquids.get(liquid) < liquidCapacity;
        }

        @Override
        public void buildConfiguration(Table table) {
            // Универсальное меню выбора фильтра (все предметы + все жидкости)
            ItemSelection.buildTable(SpatialPortBlock.this, table,
                    Vars.content.items().<UnlockableContent>as().add(Vars.content.liquids().<UnlockableContent>as()),
                    () -> filterItem != null ? filterItem : filterLiquid,
                    this::configure,
                    selectionRows, selectionColumns);
        }

        @Override
        public void draw() {
            super.draw();
            // Отрисовка иконки выбранного фильтра поверх порта
            UnlockableContent filter = filterItem != null ? filterItem : filterLiquid;
            if (filter != null) {
                Draw.rect(filter.uiIcon, x, y, 10f, 10f);
            }
        }

        @Override
        public void write(Writes write) {
            super.write(write);
            write.s(filterItem == null ? -1 : filterItem.id);
            write.s(filterLiquid == null ? -1 : filterLiquid.id);
        }

        @Override
        public void read(Reads read, byte revision) {
            super.read(read, revision);
            short itemId = read.s();
            short liqId = read.s();
            filterItem = itemId == -1 ? null : Vars.content.item(itemId);
            filterLiquid = liqId == -1 ? null : Vars.content.liquid(liqId);
        }
    }
}
