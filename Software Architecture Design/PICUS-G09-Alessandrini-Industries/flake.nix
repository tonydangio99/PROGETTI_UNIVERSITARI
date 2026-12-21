{
  description = "Java development";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixpkgs-26.05-darwin";

  outputs =
    { nixpkgs, ... }:
    let
      forAllSystems = nixpkgs.lib.genAttrs [
        "x86_64-linux"
        "aarch64-linux"
        "x86_64-darwin"
        "aarch64-darwin"
      ];
    in
    {
      devShells = forAllSystems (
        system:
        let
          pkgs = nixpkgs.legacyPackages.${system};
          jdk = pkgs.jdk25;
        in
        {
          default = pkgs.mkShell {
            packages = [
              jdk
              (pkgs.maven.override { jdk_headless = jdk; })
              pkgs.postgresql_18
              pkgs.libressl
            ];
            JAVA_HOME = jdk.home;
            # Local PostgreSQL cluster kept inside the project (see README, NixOS support).
            shellHook = ''
              export PGHOST="$PWD/.postgres"
              export PGDATA="$PGHOST/data"
              mkdir -p "$PGHOST"
            '';
          };
        }
      );
    };
}

