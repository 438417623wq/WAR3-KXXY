native LoadScriptFile takes string path, string mainFunction returns boolean
native GetEnumFilePath takes nothing returns string
native ForFiles takes string directoryPath, code func returns nothing

function AbilitiesFileEnum takes nothing returns nothing
    call LoadScriptFile(GetEnumFilePath(), "main")
    call ExecuteFunc("init")
endfunction

// The ability libraries this used to load at runtime (Scripts\abilitiesCommon*.j,
// Scripts\abilitiesUtils.j and Scripts\Abilities\**) are parsed by the engine before the map
// script runs, see WarsmashConstants.JASS_FILE_LIST. Loading them again from here re-parsed the
// same structs after the map was already running, which the interpreter rejects ("Failed to
// define struct"), and it could never run their scope initializers anyway because a late
// LoadScriptFile deliberately skips the globals initializer - so nothing was ever registered.
// Keep the entry point defined and empty: main() spawns it unconditionally.
function abilities_main takes nothing returns nothing
endfunction
