// Development server only: serves the git-ignored game-data/, so the app starts without asking.
// Never part of the distribution.
if (config.devServer) {
    const fs = require("fs");
    const path = require("path");
    const folder = path.resolve(__dirname, "../../../../game-data");
    config.devServer.static = [].concat(config.devServer.static || [], { directory: folder, publicPath: "/game-data" });
    // A browser cannot look into a folder: files.txt says what is there, a name on each line.
    config.devServer.setupMiddlewares = (middlewares, server) => {
        server.app.get("/game-data/files.txt", (_, answer) => {
            answer.type("text/plain").send(fs.existsSync(folder) ? fs.readdirSync(folder).join("\n") : "");
        });
        return middlewares;
    };
}
