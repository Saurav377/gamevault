using GameVault.Data;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace GameVault.Migrations;

[DbContext(typeof(ApplicationDbContext))]
[Migration("20261228120000_AddPublicRating")]
public partial class AddPublicRating : Migration
{
    protected override void Up(MigrationBuilder migrationBuilder)
    {
        migrationBuilder.AddColumn<double>(name: "PublicRating", table: "Games", type: "REAL", nullable: true);
    }

    protected override void Down(MigrationBuilder migrationBuilder)
    {
        migrationBuilder.DropColumn(name: "PublicRating", table: "Games");
    }
}
