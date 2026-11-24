package br.com.cpessencial.modulos.tutorial;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

/** Identifica o menu do /ajuda e guarda qual seção está em cada espaço. */
final class AjudaMenu implements InventoryHolder {

    final Map<Integer, String> secoes = new HashMap<>();
    Inventory inventario;

    @Override
    public Inventory getInventory() {
        return inventario;
    }
}
