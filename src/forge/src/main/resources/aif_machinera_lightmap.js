// Machinera 4.1.0 shadows LightTexture.lightTexture by SRG alias. Epic Fight
// makes that field public, so Mixin needs the runtime name instead of an alias.
// Leave the Minecraft field, Epic Fight access transformer and night vision intact.
function initializeCoreMod() {
    var api = Java.type('net.minecraftforge.coremod.api.ASMAPI');
    var opcodes = Java.type('org.objectweb.asm.Opcodes');
    var owner = 'com.machinera.mhera.mixin.QuantumLightmapMixin';
    var descriptor = 'Lnet/minecraft/client/renderer/texture/DynamicTexture;';
    var fieldName = api.mapField('f_109870_');
    return {
        'aif_machinera_lightmap': {
            'target': { 'type': 'CLASS', 'name': owner },
            'transformer': function (node) {
                if (fieldName !== 'f_109870_') return node;
                for (var i = 0; i < node.fields.size(); i++) {
                    var field = node.fields.get(i);
                    if (field.name !== 'lightTexture' || field.desc !== descriptor) continue;
                    // Only the old @Shadow uses an alias for this SRG name.
                    var annotations = field.visibleAnnotations;
                    if (annotations === null) continue;
                    var matches = false;
                    for (var k = 0; k < annotations.size(); k++) {
                        var entry = annotations.get(k);
                        if (entry.desc === 'Lorg/spongepowered/asm/mixin/Shadow;' &&
                                entry.values !== null && entry.values.contains('aliases') &&
                                String(entry.values).indexOf(fieldName) >= 0) matches = true;
                    }
                    if (!matches) continue;
                    field.name = fieldName;
                    for (var j = 0; j < node.methods.size(); j++) {
                        var code = node.methods.get(j).instructions;
                        for (var insn = code.getFirst(); insn !== null; insn = insn.getNext()) {
                            if (insn.getOpcode() === opcodes.GETFIELD && insn.owner === node.name &&
                                    insn.name === 'lightTexture' && insn.desc === descriptor) {
                                insn.name = fieldName;
                            }
                        }
                    }
                    api.log('INFO', 'Advera Combat Expansion matched the Machinera lightmap shadow');
                }
                return node;
            }
        }
    };
}
