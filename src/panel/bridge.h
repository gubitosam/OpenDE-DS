#pragma once

#include <string>

namespace dx {
    class UObject;
}

namespace panel {
    // Connects host() to the Java side. Does nothing on desktop builds, where the only
    // panel is debugCommand(). Game thread, once per process.
    void connectBridge();

    // Drives the panel without a second screen, for scripted runs:
    //   show <tab>      pretend a panel is showing that tab
    //   hide
    //   dump            print the last snapshot of every section
    //   save <folder>   also write every section and texture to files there (desktop)
    //   give <class>    put a new item in the player's inventory, such as "give DeusEx.MedKit"
    //   <verb> <args>   queue a command as if it had been tapped
    void debugCommand(dx::UObject* player, const std::string& line);
    bool debugGive(dx::UObject* player, const std::string& className);
}
